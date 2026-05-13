package org.jetbrains.tfsIntegration.core.tfs.labels;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LabelItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.util.Collections;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;

public class LabelItemSpecWithItems {
   private final LabelItemSpec myLabelItemSpec;
   private final List<Item> myItemsList;

   private LabelItemSpecWithItems(@NotNull LabelItemSpec labelItemSpec, @NotNull List<Item> itemsList) {
      if (labelItemSpec == null) {
         $$$reportNull$$$0(0);
      }

      if (itemsList == null) {
         $$$reportNull$$$0(1);
      }      this.myLabelItemSpec = labelItemSpec;
      this.myItemsList = itemsList;
   }

   public static LabelItemSpecWithItems createForAdd(@NotNull ItemSpec item, @NotNull VersionSpecBase version, @NotNull List<Item> itemsList) {
      if (item == null) {
         $$$reportNull$$$0(2);
      }

      if (version == null) {
         $$$reportNull$$$0(3);
      }

      if (itemsList == null) {
         $$$reportNull$$$0(4);
      }

      LabelItemSpec labelItemSpec = new LabelItemSpec();
      labelItemSpec.setItemSpec(item);
      labelItemSpec.setVersion(version);
      labelItemSpec.setEx(false);
      return new LabelItemSpecWithItems(labelItemSpec, itemsList);
   }

   public static LabelItemSpecWithItems createForRemove(@NotNull ItemAndVersion item) {
      if (item == null) {
         $$$reportNull$$$0(5);
      }

      ItemSpec itemSpec = VersionControlServer.createItemSpec(item.getItem().getItem(), item.getItem().getType() == ItemType.Folder ? RecursionType.Full : null);
      LabelItemSpec labelItemSpec = new LabelItemSpec();
      labelItemSpec.setEx(true);
      labelItemSpec.setItemSpec(itemSpec);
      labelItemSpec.setVersion(item.getVersionSpec());
      return new LabelItemSpecWithItems(labelItemSpec, Collections.emptyList());
   }

   public LabelItemSpec getLabelItemSpec() {
      return this.myLabelItemSpec;
   }

   public List<Item> getItemsList() {
      return this.myItemsList;
   }

   public String getServerPath() {
      return this.getLabelItemSpec().getItemSpec().getItem();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
