package cn.mint.tv;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/** A fitted home preview; a full viewport lets PlayerView center any video aspect. */
final class PreviewFrame extends FrameLayout {
    private boolean fullViewport;
    PreviewFrame(Context context){super(context);}
    void fullViewport(boolean full){fullViewport=full;requestLayout();}
    @Override public boolean onInterceptTouchEvent(MotionEvent event){return true;}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(fullViewport){super.onMeasure(widthSpec,heightSpec);return;}
        int width=MeasureSpec.getSize(widthSpec),height=MeasureSpec.getSize(heightSpec);
        int chosen=Math.min(height,Math.round(width*9f/16));
        super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(width,Math.round(chosen*16f/9)),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(chosen,MeasureSpec.EXACTLY));
    }
}
