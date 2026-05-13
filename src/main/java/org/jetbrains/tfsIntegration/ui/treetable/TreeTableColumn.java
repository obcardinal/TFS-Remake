package org.jetbrains.tfsIntegration.ui.treetable;

public abstract class TreeTableColumn<T> {
   private final String myCaption;
   private final int myWidth;

   public TreeTableColumn(String caption, int width) {
      myCaption = caption;
      myWidth = width;
   }

   public abstract String getPresentableString(T value);

   public String getCaption() {
      return myCaption;
   }

   public int getWidth() {
      return myWidth;
   }
}
