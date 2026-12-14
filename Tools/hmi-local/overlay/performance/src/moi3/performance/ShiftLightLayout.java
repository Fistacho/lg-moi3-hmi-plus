package moi3.performance;

/** Bar position in the factory tile's clipped viewport. */
final class ShiftLightLayout {
    private ShiftLightLayout(){}

    static int[] bar(int itemWidth,int backgroundWidth,int dialShift,int displayPosition){
        int width=Math.min(442,itemWidth-112);
        int left=(itemWidth-width)/2+dialShift-60;
        if(displayPosition==5){
            // The right-hand frame slopes into the visible host at the height
            // of the first row. Keep its label and end ticks inside that edge.
            int leftInset=104,rightInset=46;
            left=leftInset+dialShift-60;
            width=Math.min(width,itemWidth-leftInset-rightInset);
        }else if(displayPosition==0){
            // The left-edge diagonal cuts half the outer crop at tile mid-height.
            int crop=backgroundWidth-itemWidth;
            int visibleCenter=itemWidth/2+dialShift-60-crop/4;
            width=Math.min(width,2*visibleCenter);
            left=visibleCenter-width/2;
        }else{
            left=Math.max(42,left);
        }
        return new int[]{left,width};
    }
}
