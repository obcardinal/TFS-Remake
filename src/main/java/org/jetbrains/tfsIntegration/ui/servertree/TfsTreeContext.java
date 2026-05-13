package org.jetbrains.tfsIntegration.ui.servertree;

import com.intellij.openapi.util.Condition;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TfsTreeContext {
   public final ServerInfo myServer;
   private final boolean myFoldersOnly;
   private final Object myProjectOrComponent;
   @Nullable
   private final Condition<? super String> myFilter;

   public TfsTreeContext(ServerInfo server, boolean foldersOnly, Object projectOrComponent, Condition<? super String> filter) {
      this.myServer = server;
      this.myFoldersOnly = foldersOnly;
      this.myFilter = filter;
      this.myProjectOrComponent = projectOrComponent;
   }

   public boolean isAccepted(String path) {
      return this.myFilter == null || this.myFilter.value(path);
   }

   public List<Item> getChildItems(String path) throws TfsException {
      return this.myServer.getVCS().getChildItems(path, this.myFoldersOnly, this.myProjectOrComponent, TFSBundle.message("loading.items"));
   }
}
