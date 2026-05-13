package org.jetbrains.tfsIntegration.core.tfs.operations;

import com.intellij.openapi.util.io.FileUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;

public class GetOperationsUtil {
   public GetOperationsUtil() {
   }

   static List<GetOperation> sortGetOperations(Collection<? extends GetOperation> getOperations) {
      List<GetOperation> result = new ArrayList(getOperations.size());

      GetOperation newOperation;
      int positionToInsert;
      for(Iterator var2 = getOperations.iterator(); var2.hasNext(); result.add(positionToInsert, newOperation)) {
         newOperation = (GetOperation)var2.next();
         TFSVcs.assertTrue(newOperation.getSlocal() != null || newOperation.getTlocal() != null);
         positionToInsert = result.size();
         if (newOperation.getSlocal() != null) {
            File newOpPath = VersionControlPath.getFile(newOperation.getSlocal());

            for(int i = 0; i < result.size(); ++i) {
               GetOperation existingOperation = (GetOperation)result.get(i);
               if (existingOperation.getSlocal() == null || FileUtil.isAncestor(newOpPath, VersionControlPath.getFile(existingOperation.getSlocal()), false)) {
                  positionToInsert = i;
                  break;
               }
            }
         }
      }

      return result;
   }

   public static void updateSourcePaths(List<? extends GetOperation> sortedOperations, int index, GetOperation operation) {
      Iterator var3 = sortedOperations.subList(index + 1, sortedOperations.size()).iterator();

      while(var3.hasNext()) {
         GetOperation operationToUpdate = (GetOperation)var3.next();
         if (operationToUpdate.getSlocal() != null) {
            String updated = operationToUpdate.getSlocal().replace(operation.getSlocal(), operation.getTlocal());
            operationToUpdate.setSlocal(updated);
         }
      }

   }
}
