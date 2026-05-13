package org.jetbrains.tfsIntegration.webservice;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.ClassLoaderUtil;
import com.intellij.openapi.util.Condition;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.util.ThrowableComputable;
import com.intellij.util.WaitForProgressToShow;
import com.intellij.util.concurrency.Semaphore;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.config.TfsServerConnectionHelper;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManagerCompat;
import org.jetbrains.tfsIntegration.exceptions.AuthCancelledException;
import org.jetbrains.tfsIntegration.exceptions.ConnectionFailedException;
import org.jetbrains.tfsIntegration.exceptions.ConnectionTimeoutException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.exceptions.TfsExceptionManager;
import org.jetbrains.tfsIntegration.exceptions.UnauthorizedException;
import org.jetbrains.tfsIntegration.exceptions.UserCancelledException;
import org.jetbrains.tfsIntegration.ui.TfsLoginDialog;

public class TfsRequestManager {
   private static final long POLL_TIMEOUT = 200L;
   private static final Map<URI, TfsRequestManager> ourInstances = new HashMap();
   private static final Logger LOG = Logger.getInstance(TfsRequestManager.class.getName());
   @Nullable
   private final URI myServerUri;
   private static final ReentrantLock ourShowDialogLock = new ReentrantLock();
   private final ReentrantLock myRequestLock = new ReentrantLock();

   private TfsRequestManager(@Nullable URI serverUri) {
      this.myServerUri = serverUri;
   }

   public static synchronized TfsRequestManager getInstance(@Nullable URI serverUri) {
      TfsRequestManager result = (TfsRequestManager)ourInstances.get(serverUri);
      if (result == null) {
         result = new TfsRequestManager(serverUri);
         ourInstances.put(serverUri, result);
      }

      return result;
   }

   public <T> T executeRequestInBackground(Object projectOrComponent, boolean force, TfsRequestManager.Request<T> request) throws TfsException {
      LOG.assertTrue(!ApplicationManager.getApplication().isDispatchThread());
      LOG.assertTrue(this.myServerUri != null);
      boolean showDialog = this.shouldShowDialog(force);
      Ref<String> message = new Ref();
      Ref<TfsException> retryError = new Ref();
      Ref<Credentials> credentials = new Ref(TFSConfigurationManager.getInstance().getCredentials(this.myServerUri));
      Ref<Credentials> expectedStoredCredentials = new Ref((Credentials)credentials.get());

      while(true) {
         ProgressIndicator pi;
         if (showDialog || !message.isNull()) {
            try {
               ourShowDialogLock.lock();
               ProgressManager.checkCanceled();
	               showDialog = this.shouldShowDialog(force);
	               if (message.isNull() && !showDialog) {
	                  Credentials storedCredentials = TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);
	                  credentials.set(storedCredentials);
	                  expectedStoredCredentials.set(storedCredentials);
	               } else {
                  if (!message.isNull()) {
                     Credentials storedCredentials = TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);
                     if (isEntraCredentials(storedCredentials)) {
                        credentials.set(storedCredentials);
                        expectedStoredCredentials.set(storedCredentials);
                        throw retryError.isNull() ? new AuthCancelledException(this.myServerUri) : (TfsException)retryError.get();
                     }
                  }
                  pi = ProgressManager.getInstance().getProgressIndicator();
                  if (pi != null) {
                     WaitForProgressToShow.execute(pi);
                  }

                  Ref<Boolean> ok = new Ref();
                  ApplicationManager.getApplication().invokeAndWait(() -> {
                     if (message.isNull()) {
                        try {
                           if (!this.shouldShowDialog(force)) {
                              Credentials storedCredentials = TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);
                              credentials.set(storedCredentials);
                              expectedStoredCredentials.set(storedCredentials);
                              ok.set(true);
                              return;
                           }
                        } catch (UserCancelledException var7) {
                           ok.set(false);
                           return;
                        }
                     }

                     TfsLoginDialog d;
                     if (projectOrComponent instanceof JComponent) {
                        d = new TfsLoginDialog((JComponent)projectOrComponent, this.myServerUri, (Credentials)credentials.get(), false, (Condition)null);
                     } else {
                        d = new TfsLoginDialog((Project)projectOrComponent, this.myServerUri, (Credentials)credentials.get(), false, (Condition)null);
                     }

                     d.setMessage((String)message.get());
                     if (d.showAndGet()) {
                        credentials.set(d.getCredentials());
                        ok.set(true);
                     } else {
                        ok.set(false);
                     }

                  });
                  if (!(Boolean)ok.get()) {
                     if (!force) {
                        TFSConfigurationManager.getInstance().setAuthCanceled(this.myServerUri, projectOrComponent);
                     }

                     throw new AuthCancelledException(this.myServerUri);
                  }
               }
            } finally {
               ourShowDialogLock.unlock();
            }
         }

         LOG.assertTrue(!credentials.isNull());

         boolean lockAcquired = false;
         try {
            if (request.shouldSerializeWithServer()) {
               this.myRequestLock.lock();
               lockAcquired = true;
            }
	            ProgressManager.checkCanceled();
	            pi = ProgressManager.getInstance().getProgressIndicator();
	            T result = TfsRequestManager.<T>executeRequestImpl(this.myServerUri, credentials, request, pi);
	            storeRequestCredentials(this.myServerUri, (Credentials)expectedStoredCredentials.get(), (Credentials)credentials.get());
	            return result;
         } catch (ProcessCanceledException var18) {
            throw var18;
         } catch (Exception var18) {
            TfsException tfsException = TfsExceptionManager.processException(var18);
            logRequestException(tfsException);
	            if (!(tfsException instanceof UnauthorizedException)) {
	               if (!(tfsException instanceof ConnectionFailedException)) {
	                  storeRequestCredentials(this.myServerUri, (Credentials)expectedStoredCredentials.get(), (Credentials)credentials.get());
	               }

               throw tfsException;
            }

	            if (isEntraCredentials((Credentials)credentials.get())) {
	               throw tfsException;
	            }
	            retryError.set(tfsException);
	            message.set(getMessage(tfsException, ((Credentials)credentials.get()).getType()));
         } finally {
            if (lockAcquired) {
               this.myRequestLock.unlock();
            }
         }
      }
   }

   public static <T> T executeRequest(URI serverUri, Object projectOrComponent, TfsRequestManager.Request<T> request) throws TfsException {
      return executeRequest(serverUri, projectOrComponent, false, request);
   }

   public static <T> T executeRequest(URI serverUri, Object projectOrComponent, boolean force, TfsRequestManager.Request<T> request) throws TfsException {
      return ApplicationManager.getApplication().isDispatchThread() ? getInstance(serverUri).executeRequestInForeground(projectOrComponent, false, (Credentials)null, force, request) : getInstance(serverUri).executeRequestInBackground(projectOrComponent, force, request);
   }

   public <T> T executeRequestInForeground(Object projectOrComponent, boolean reportErrorsInDialog, @Nullable Credentials overrideCredentials, boolean force, TfsRequestManager.Request<T> request) throws TfsException {
      return this.executeRequestInForeground(projectOrComponent, request, (String)null, (TfsException)null, reportErrorsInDialog, overrideCredentials, force);
   }

   private <T> T executeRequestInForeground(Object projectOrComponent, TfsRequestManager.Request<T> request, @Nullable String errorMessage, @Nullable TfsException retryError, boolean reportErrorsInDialog, @Nullable Credentials overrideCredentials, boolean force) throws TfsException {
      LOG.assertTrue(ApplicationManager.getApplication().isDispatchThread());
      Ref<T> result = new Ref();
      Ref<TfsException> fatalError = new Ref();
	      if (errorMessage != null || shouldShowLoginDialogForCredentials(overrideCredentials, force)) {
	         Ref<Credentials> credentials = new Ref(overrideCredentials != null ? overrideCredentials : (this.myServerUri != null ? TFSConfigurationManager.getInstance().getCredentials(this.myServerUri) : null));
	         if (errorMessage != null && overrideCredentials == null && isEntraCredentials((Credentials)credentials.get())) {
	            throw retryError != null ? retryError : new AuthCancelledException(this.myServerUri);
	         }
	         Ref<Credentials> expectedStoredCredentials = new Ref((Credentials)credentials.get());
	         Condition<TfsLoginDialog> condition = (dialog) -> {
	            TfsRequestManager.ExecuteSession<T> session = new TfsRequestManager.ExecuteSession(dialog.getCredentials(), dialog.getContentPane(), request, dialog.getUri());
            if (!session.execute()) {
               return false;
            } else {
               TfsException error = session.getError();
               ProcessCanceledException canceled = session.getCanceled();
               if (canceled != null) {
                  throw canceled;
               }
               if (error != null) {
                  if (error instanceof UnauthorizedException || this.myServerUri == null || reportErrorsInDialog) {
                     if (error instanceof UnauthorizedException && this.myServerUri != null &&
                         isEntraCredentials(TFSConfigurationManager.getInstance().getCredentials(this.myServerUri))) {
                        fatalError.set(error);
                        return true;
                     }
                     dialog.setMessage(getMessage(error, dialog.getCredentials().getType()));
                     return false;
                  }

	                  fatalError.set(error);
	                  if (!(error instanceof ConnectionFailedException)) {
	                     storeRequestCredentials(dialog.getUri(), (Credentials)expectedStoredCredentials.get(), session.getCredentials());
	                  }
	               } else {
	                  storeRequestCredentials(dialog.getUri(), (Credentials)expectedStoredCredentials.get(), session.getCredentials());
	                  result.set(session.myResult);
	               }

               return true;
            }
         };
         TfsLoginDialog d;
         if (projectOrComponent instanceof JComponent) {
            d = new TfsLoginDialog((JComponent)projectOrComponent, this.myServerUri, (Credentials)credentials.get(), this.myServerUri == null, condition);
         } else {
            d = new TfsLoginDialog((Project)projectOrComponent, this.myServerUri, (Credentials)credentials.get(), this.myServerUri == null, condition);
         }

         if (errorMessage != null) {
            d.setMessage(errorMessage);
         }

         if (d.showAndGet()) {
            if (fatalError.isNull()) {
               return result.get();
            } else {
               throw (TfsException)fatalError.get();
            }
         } else {
            if (!force && this.myServerUri != null) {
               TFSConfigurationManager.getInstance().setAuthCanceled(this.myServerUri, projectOrComponent);
            }

            throw new AuthCancelledException(this.myServerUri);
         }
	      } else {
	         LOG.assertTrue(this.myServerUri != null);
	         Credentials expectedStoredCredentials = overrideCredentials != null ? null : TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);
	         Credentials credentials = overrideCredentials != null ? overrideCredentials : expectedStoredCredentials;
	         TfsRequestManager.ExecuteSession<T> session = new TfsRequestManager.ExecuteSession(credentials, projectOrComponent, request, this.myServerUri);
         if (!session.execute()) {
            throw new UserCancelledException();
         } else {
            TfsException error = session.getError();
            ProcessCanceledException canceled = session.getCanceled();
            if (canceled != null) {
               throw canceled;
            }
		            if (error instanceof UnauthorizedException && credentials != null && !isEntraCredentials(credentials)) {
		               Credentials storedCredentials = overrideCredentials != null ? null : TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);
		               if (isEntraCredentials(storedCredentials)) {
		                  throw error;
		               }
		               return this.executeRequestInForeground(projectOrComponent, request, getMessage(error, credentials.getType()), error, reportErrorsInDialog, overrideCredentials, force);
		            } else {
	               storeRequestCredentials(this.myServerUri, expectedStoredCredentials, session.getCredentials());
	               if (error == null) {
                  return session.myResult;
               } else {
                  throw error;
               }
            }
         }
      }
   }

   private static String getMessage(TfsException error, Credentials.Type type) {
      if (error instanceof ConnectionFailedException && ((ConnectionFailedException)error).getHttpStatusCode() == 302) {
         return type == Credentials.Type.Alternate ? TFSBundle.message("unauthorized") : TFSBundle.message("consider.using.alternate.credentials", error.getMessage());
      } else {
         return error.getMessage();
      }
   }

	   private static void logRequestException(TfsException tfsException) {
      if (tfsException instanceof ConnectionTimeoutException || tfsException instanceof ConnectionFailedException) {
         LOG.info("TFS request transport failure: " + tfsException.getClass().getSimpleName() + ": " + tfsException.getMessage());
      } else {
         LOG.warn(tfsException);
      }
	   }

	   private static void storeRequestCredentials(URI serverUri,
	                                               @Nullable Credentials expectedStoredCredentials,
	                                               @Nullable Credentials credentials) {
	      if (serverUri == null || credentials == null) {
	         return;
	      }
		      if (isEntraCredentials(expectedStoredCredentials) && !isEntraCredentials(credentials)) {
		         return;
		      }
		      TFSConfigurationManager.getInstance().storeCredentialsIfCurrent(serverUri, expectedStoredCredentials, credentials);
	   }

	   private static boolean isEntraCredentials(@Nullable Credentials credentials) {
	      return credentials != null && credentials.getType() == Credentials.Type.EntraOAuth;
	   }

	   private boolean shouldShowDialog(boolean force) throws UserCancelledException {
      if (this.myServerUri == null) {
         return true;
      } else if (TFSConfigurationManagerCompat.isServerRemoved(TFSConfigurationManager.getInstance(), this.myServerUri)) {
         throw new AuthCancelledException(this.myServerUri);
      } else if (!force && TFSConfigurationManager.getInstance().isAuthCanceled(this.myServerUri)) {
         throw new AuthCancelledException(this.myServerUri);
      } else {
         return shouldShowLoginDialog(this.myServerUri);
      }
   }

   private boolean shouldShowLoginDialogForCredentials(@Nullable Credentials overrideCredentials, boolean force) throws UserCancelledException {
	      return overrideCredentials == null && this.shouldShowDialog(force);
	   }

	   public static boolean shouldShowLoginDialog(URI serverUri) {
	      Credentials credentials = TFSConfigurationManager.getInstance().getCredentials(serverUri);
	      if (credentials == null) {
	         return true;
	      }
	      if (isEntraCredentials(credentials)) {
	         return false;
	      }
	      return credentials.shouldShowLoginDialog() || TfsLoginDialog.shouldPromptForProxyPassword(true);
	   }

   private static <T> T executeRequestImpl(URI serverUri, Ref<Credentials> credentialsRef, TfsRequestManager.Request<T> request, ProgressIndicator pi) throws Exception {
      return ClassLoaderUtil.computeWithClassLoader(TfsRequestManager.class.getClassLoader(), () -> {
         Credentials credentials = (Credentials)credentialsRef.get();
         boolean needsAuthentication = credentials == null || request.retrieveAuthorizedCredentials() && (credentials.getUserName().length() == 0 || credentials.getDomain().length() == 0);
         if (needsAuthentication) {
            TfsServerConnectionHelper.ServerDescriptor descriptor = TfsServerConnectionHelper.connect(serverUri, (Credentials)credentialsRef.get(), true, pi);
            credentialsRef.set(descriptor.authorizedCredentials);
         }

         return request.execute((Credentials)credentialsRef.get(), serverUri, pi);
      });
   }

   private class ExecuteSession<T> implements Runnable {
      private final Ref<Credentials> myCredentials;
      private final Object myProjectOrComponent;
      private final TfsRequestManager.Request<T> myRequest;
      private final URI myCurrentServerUri;
      private T myResult;
      private TfsException myError;
      private ProcessCanceledException myCanceled;
      private volatile boolean myWaitCanceled;

      ExecuteSession(Credentials credentials, Object projectOrComponent, TfsRequestManager.Request<T> request, URI currentServerUri) {
         this.myCredentials = Ref.create(credentials);
         this.myProjectOrComponent = projectOrComponent;
         this.myRequest = request;
         this.myCurrentServerUri = currentServerUri;
      }

      public TfsException getError() {
         return this.myError;
      }

      public ProcessCanceledException getCanceled() {
         return this.myCanceled;
      }

      public Credentials getCredentials() {
         return (Credentials)this.myCredentials.get();
      }

      public void run() {
         Application application = ApplicationManager.getApplication();
         if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
            this.myCanceled = new ProcessCanceledException();
            this.myWaitCanceled = true;
            return;
         }
         ProgressIndicator pi = ProgressManager.getInstance().getProgressIndicator();
         Semaphore done = new Semaphore();
         if (pi != null) {
            pi.setIndeterminate(true);
         }
         done.down();
         Future<?> requestTask = application.executeOnPooledThread(() -> {
            boolean lockAcquired = false;
            try {
               if (isForegroundRequestCanceled(pi)) {
                  this.myCanceled = new ProcessCanceledException();
                  return;
               }
               if (this.myRequest.shouldSerializeWithServer()) {
                  TfsRequestManager.this.myRequestLock.lock();
                  lockAcquired = true;
               }
               if (isForegroundRequestCanceled(pi)) {
                  this.myCanceled = new ProcessCanceledException();
                  return;
               }
               this.myResult = TfsRequestManager.executeRequestImpl(this.myCurrentServerUri, this.myCredentials, this.myRequest, pi);
            } catch (ProcessCanceledException var7) {
               this.myCanceled = var7;
            } catch (Exception var7) {
               this.myError = TfsExceptionManager.processException(var7);
               TfsRequestManager.logRequestException(this.myError);
            } finally {
               if (lockAcquired) {
                  TfsRequestManager.this.myRequestLock.unlock();
               }
               done.up();
            }

         });

         while(!done.waitFor(POLL_TIMEOUT) && !isForegroundRequestCanceled(pi)) {
            ;
         }
         if (isForegroundRequestCanceled(pi)) {
            if (this.myCanceled == null) {
               this.myCanceled = new ProcessCanceledException();
            }
            this.myWaitCanceled = true;
            requestTask.cancel(true);
         }

      }

      public boolean execute() {
         Project project = this.myProjectOrComponent instanceof Project ? (Project)this.myProjectOrComponent : null;
         JComponent component = this.myProjectOrComponent instanceof JComponent ? (JComponent)this.myProjectOrComponent : null;
         boolean completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(this, this.myRequest.getProgressTitle((Credentials)this.myCredentials.get(), this.myCurrentServerUri), true, project, component);
         return completed && !this.myWaitCanceled;
      }

      private boolean isForegroundRequestCanceled(@Nullable ProgressIndicator pi) {
         Application application = ApplicationManager.getApplication();
         return (pi != null && pi.isCanceled())
             || application == null
             || application.isDisposed()
             || application.isDisposeInProgress();
      }
   }

   public abstract static class Request<T> {
      private final String myProgressTitle;

      public Request(String progressTitle) {
         this.myProgressTitle = progressTitle;
      }

      public abstract T execute(Credentials var1, URI var2, @Nullable ProgressIndicator var3) throws Exception;

      @NotNull
      public String getProgressTitle(Credentials credentials, URI serverUri) {
         String var10000 = this.myProgressTitle;
         if (this.myProgressTitle == null) {
            $$$reportNull$$$0(0);
         }

         return var10000;
      }

      public boolean retrieveAuthorizedCredentials() {
         return true;
      }

      public boolean shouldSerializeWithServer() {
         return true;
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
