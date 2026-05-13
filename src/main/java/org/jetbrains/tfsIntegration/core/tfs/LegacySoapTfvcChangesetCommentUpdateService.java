package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.UpdateChangeset;
import java.net.URI;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthCredentials;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateResult;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateService;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.webservice.TfsRequestManager;

public final class LegacySoapTfvcChangesetCommentUpdateService {
  private final URI serverUri;
  private final Executor executor;

  public LegacySoapTfvcChangesetCommentUpdateService(URI serverUri) {
    this(serverUri, new DefaultExecutor());
  }

  LegacySoapTfvcChangesetCommentUpdateService(URI serverUri, Executor executor) {
    this.serverUri = Objects.requireNonNull(serverUri, "serverUri");
    this.executor = Objects.requireNonNull(executor, "executor");
  }

	  public RestTfvcChangesetCommentUpdateResult updateComment(Object projectOrComponent,
                                                            int changesetId,
                                                            String comment) {
    if (changesetId <= 0) {
      return RestTfvcChangesetCommentUpdateResult.invalidInput(
          changesetId,
          "Invalid TFVC changeset number specified.");
    }
    String safeComment = comment == null ? "" : comment;
    if (safeComment.length() > RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH) {
      return RestTfvcChangesetCommentUpdateResult.invalidInput(
          changesetId,
          "TFVC changeset comment is too long. Maximum supported length is "
              + RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH + " characters.");
    }

    try {
      executor.updateComment(serverUri, projectOrComponent, changesetId, safeComment);
      return RestTfvcChangesetCommentUpdateResult.legacySoapSuccess(changesetId, safeComment);
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (TfsException e) {
      return RestTfvcChangesetCommentUpdateResult.failed(
          changesetId,
          "Legacy TFVC SOAP changeset comment update failed: " + SecretRedactor.redact(e.getMessage()),
          e.getMessage());
    } catch (RuntimeException e) {
      return RestTfvcChangesetCommentUpdateResult.failed(
          changesetId,
          "Legacy TFVC SOAP changeset comment update failed: " + SecretRedactor.redact(e.getMessage()),
          e.getMessage());
    }
	  }

  public static boolean canUseLegacySoapFallback(URI serverUri) {
    return canUseLegacySoapFallback(TFSConfigurationManager.getInstance().getCredentials(serverUri));
  }

  static boolean canUseLegacySoapFallback(@Nullable Credentials credentials) {
    return !EntraOAuthCredentials.isEntraOAuth(credentials);
  }

	  interface Executor {
    void updateComment(URI serverUri, Object projectOrComponent, int changesetId, String comment)
        throws TfsException;
  }

  private static final class DefaultExecutor implements Executor {
    @Override
    public void updateComment(final URI serverUri,
                              Object projectOrComponent,
                              final int changesetId,
                              final String comment) throws TfsException {
      final TfsBeansHolder beans = new TfsBeansHolder(serverUri);
      TfsRequestManager.executeRequest(
          serverUri,
          projectOrComponent,
          new TfsRequestManager.Request<Void>("Updating TFVC changeset comment") {
	            @Override
	            public Void execute(Credentials credentials, URI serverUri, @Nullable ProgressIndicator pi)
	                throws Exception {
              if (!canUseLegacySoapFallback(credentials)) {
                throw new TfsException(
                    "Legacy TFVC SOAP changeset comment update is disabled for Microsoft Entra REST-only credentials.");
              }
	              UpdateChangeset update = new UpdateChangeset();
              update.setChangeset(changesetId);
              update.setComment(comment);
              beans.getRepositoryStub(credentials, pi).updateChangeset(update);
              return null;
            }
          });
    }
  }
}
