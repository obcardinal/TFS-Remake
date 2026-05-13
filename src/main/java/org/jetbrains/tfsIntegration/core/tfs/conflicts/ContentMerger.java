package org.jetbrains.tfsIntegration.core.tfs.conflicts;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import java.io.IOException;
import org.jetbrains.tfsIntegration.ui.ContentTriplet;

public interface ContentMerger {
   boolean mergeContent(Conflict var1, ContentTriplet var2, Project var3, VirtualFile var4, String var5, VcsRevisionNumber var6) throws IOException, VcsException;
}
