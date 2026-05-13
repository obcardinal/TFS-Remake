package org.jetbrains.tfsIntegration.webservice.auth;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.SystemInfo;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.apache.commons.httpclient.NTCredentials;
import org.apache.commons.httpclient.auth.AuthenticationException;
import org.apache.commons.httpclient.params.HttpMethodParams;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.webservice.WebServiceHelper;

public class NativeNTLM2Scheme extends NTLM2Scheme {
   private static final Logger LOG = Logger.getInstance(NativeNTLM2Scheme.class.getName());
   @Nullable
   private final Object myAuthSequenceObject;
   @Nullable
   private final Method myGetAuthHeaderMethod;

   public NativeNTLM2Scheme() {
      Pair<Object, Method> pair = createNativeAuthSequence();
      this.myAuthSequenceObject = Pair.getFirst(pair);
      this.myGetAuthHeaderMethod = (Method)Pair.getSecond(pair);
   }

   @Nullable
   private static Pair<Object, Method> createNativeAuthSequence() {
      boolean java7 = SystemInfo.isJavaVersionAtLeast(7, 0, 0);

      try {
         Class clazz = java7 ? Class.forName("sun.net.www.protocol.http.ntlm.NTLMAuthSequence") : Class.forName("sun.net.www.protocol.http.NTLMAuthSequence");
         if (clazz == null) {
            return null;
         } else {
            Constructor constructor = clazz.getDeclaredConstructor(String.class, String.class, String.class);
            constructor.setAccessible(true);
            Object sequence = constructor.newInstance(null, null, null);
            Method method = clazz.getMethod("getAuthHeader", String.class);
            return method == null ? null : Pair.create(sequence, method);
         }
      } catch (Throwable var5) {
         LOG.debug(var5);
         return null;
      }
   }

   protected String getType1MessageResponse(NTCredentials ntcredentials, HttpMethodParams params) {
      if (params.getBooleanParameter(WebServiceHelper.USE_NATIVE_CREDENTIALS, false) && this.myAuthSequenceObject != null) {
         try {
            return (String)this.myGetAuthHeaderMethod.invoke(this.myAuthSequenceObject, null);
         } catch (Throwable var4) {
            LOG.warn("Native authentication failed", var4);
            return "";
         }
      } else {
         return super.getType1MessageResponse(ntcredentials, params);
      }
   }

   protected String getType3MessageResponse(String type2message, NTCredentials ntcredentials, HttpMethodParams params) throws AuthenticationException {
      if (params.getBooleanParameter(WebServiceHelper.USE_NATIVE_CREDENTIALS, false) && this.myAuthSequenceObject != null) {
         try {
            return (String)this.myGetAuthHeaderMethod.invoke(this.myAuthSequenceObject, type2message);
         } catch (Throwable var5) {
            LOG.warn("Native authentication failed", var5);
            return "";
         }
      } else {
         return super.getType3MessageResponse(type2message, ntcredentials, params);
      }
   }

   public static boolean isAvailable() {
      return createNativeAuthSequence() != null;
   }
}
