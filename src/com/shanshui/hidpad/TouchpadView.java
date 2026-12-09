package com.shanshui.hidpad;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class TouchpadView extends View {

    public interface Listener {
        void onMove(int dx, int dy);
        void onScroll(int amount);
    }

    private Listener listener;
    private float lastX, lastY, lastScrollY = 0f;
    private boolean scrolling = false;
    private static final float SENS = 1.7f;

    public TouchpadView(Context c) { super(c); }
    public TouchpadView(Context c, AttributeSet a) { super(c, a); }

    public void setListener(Listener l) { this.listener = l; }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                scrolling = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() >= 2) {
                    scrolling = true;
                    lastScrollY = (e.getY(0) + e.getY(1)) / 2f;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (scrolling && e.getPointerCount() >= 2) {
                    float y = (e.getY(0) + e.getY(1)) / 2f;
                    float dy = lastScrollY - y;
                    if (Math.abs(dy) > 7f) {
                        int amt = (int) (dy / 14f);
                        if (amt == 0) amt = dy > 0 ? 1 : -1;
                        if (listener != null) listener.onScroll(amt);
                        lastScrollY = y;
                    }
                } else if (e.getPointerCount() == 1) {
                    float dx = e.getX() - lastX;
                    float dy = e.getY() - lastY;
                    lastX = e.getX();
                    lastY = e.getY();
                    int ix = Math.round(dx * SENS);
                    int iy = Math.round(dy * SENS);
                    if ((ix != 0 || iy != 0) && listener != null) listener.onMove(ix, iy);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                scrolling = false;
                lastX = e.getX(0);
                lastY = e.getY(0);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                scrolling = false;
                break;
        }
        return true;
    }
}
