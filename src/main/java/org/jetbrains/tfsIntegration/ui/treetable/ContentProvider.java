package org.jetbrains.tfsIntegration.ui.treetable;

import java.util.Collection;

public interface ContentProvider<T> {
   Collection<? extends T> getRoots();

   Collection<? extends T> getChildren(T node);
}
