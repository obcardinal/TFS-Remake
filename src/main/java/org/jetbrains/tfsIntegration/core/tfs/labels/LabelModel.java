package org.jetbrains.tfsIntegration.core.tfs.labels;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LabelItemSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;

public class LabelModel {
   private final List<LabelItemSpecWithItems> myLabelSpecs = new ArrayList();
   private static final Comparator<LabelItemSpecWithItems> ITEM_SPEC_PARENT_FIRST = (o1, o2) -> {
      return VersionControlPath.compareParentToChild(o1.getServerPath(), o2.getServerPath());
   };
   private static final Comparator<LabelItemSpecWithItems> ITEM_SPEC_CHILDREN_FIRST = (o1, o2) -> {
      return -VersionControlPath.compareParentToChild(o1.getServerPath(), o2.getServerPath());
   };
   private static final Comparator<ItemAndVersion> ITEM_AND_VERSION_PARENT_FIRST = (o1, o2) -> {
      return VersionControlPath.compareParentToChild(o1.getServerPath(), o1.isDirectory(), o2.getServerPath(), o2.isDirectory());
   };

   public LabelModel() {
   }

   public void add(@NotNull LabelItemSpecWithItems newSpec) {
      if (newSpec == null) {
         $$$reportNull$$$0(0);
      }

      Iterator iterator = this.myLabelSpecs.iterator();

      while(iterator.hasNext()) {
         LabelItemSpecWithItems existingSpec = (LabelItemSpecWithItems)iterator.next();
         if (VersionControlPath.isUnder(newSpec.getServerPath(), existingSpec.getServerPath())) {
            iterator.remove();
         }
      }

      this.myLabelSpecs.add(newSpec);
   }

   public void addAll(List<LabelItemSpecWithItems> newSpecs) {
      Collections.sort(newSpecs, ITEM_SPEC_CHILDREN_FIRST);
      Iterator var2 = newSpecs.iterator();

      while(var2.hasNext()) {
         LabelItemSpecWithItems spec = (LabelItemSpecWithItems)var2.next();
         this.add(spec);
      }

   }

   public List<ItemAndVersion> calculateItemsToDisplay() {
      Collections.sort(this.myLabelSpecs, ITEM_SPEC_PARENT_FIRST);
      List<ItemAndVersion> result = new ArrayList();

      for(int i = 0; i < this.myLabelSpecs.size(); ++i) {
         LabelItemSpecWithItems labelSpec = (LabelItemSpecWithItems)this.myLabelSpecs.get(i);
         Iterator var4 = labelSpec.getItemsList().iterator();

         while(var4.hasNext()) {
            Item item = (Item)var4.next();
            boolean appearsUnderChild = false;

            for(int j = i + 1; j < this.myLabelSpecs.size(); ++j) {
               if (VersionControlPath.isUnder(((LabelItemSpecWithItems)this.myLabelSpecs.get(j)).getServerPath(), item.getItem())) {
                  appearsUnderChild = true;
                  break;
               }
            }

            if (!appearsUnderChild) {
               result.add(new ItemAndVersion(item, labelSpec.getLabelItemSpec().getVersion()));
            }
         }
      }

      Collections.sort(result, ITEM_AND_VERSION_PARENT_FIRST);
      return result;
   }

   public List<LabelItemSpec> getLabelItemSpecs() {
      Collections.sort(this.myLabelSpecs, ITEM_SPEC_PARENT_FIRST);
      List<LabelItemSpec> result = new ArrayList(this.myLabelSpecs.size());
      Iterator var2 = this.myLabelSpecs.iterator();

      while(var2.hasNext()) {
         LabelItemSpecWithItems labelSpec = (LabelItemSpecWithItems)var2.next();
         result.add(labelSpec.getLabelItemSpec());
      }

      return result;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
