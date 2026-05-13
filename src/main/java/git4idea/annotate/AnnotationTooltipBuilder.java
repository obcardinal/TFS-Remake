package git4idea.annotate;

import com.intellij.openapi.project.Project;

public final class AnnotationTooltipBuilder {
   private AnnotationTooltipBuilder() {
   }

   public static String buildSimpleTooltip(Project var0, boolean var1, String var2, String var3, String var4) {
      return com.intellij.openapi.vcs.annotate.AnnotationTooltipBuilder.buildSimpleTooltip(var0, var1, var2, var3, var4);
   }
}
