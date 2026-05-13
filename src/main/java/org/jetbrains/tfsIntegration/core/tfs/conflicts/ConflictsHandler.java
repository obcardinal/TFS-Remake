package org.jetbrains.tfsIntegration.core.tfs.conflicts;

import org.jetbrains.tfsIntegration.exceptions.TfsException;

public interface ConflictsHandler {
   void resolveConflicts(ResolveConflictHelper var1) throws TfsException;
}
