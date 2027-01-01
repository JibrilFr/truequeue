package io.github.jibrilfr.truequeue.extension.shortcut;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

/** Takes the place of the icon of a button. The app sets the icons again at every change of page, but the cover stays. */
@SuppressLint({"AppCompatCustomView", "ViewConstructor"})
final class CoverView extends ImageView {

    private static final int CORNER_DP = 4;

    private boolean hasCover;

    private CoverView(ImageView icon) {
        super(icon.getContext());
        setId(icon.getId());
        setImageDrawable(icon.getDrawable());
        final float corner = CORNER_DP * getResources().getDisplayMetrics().density;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                // The place of the icon is not always a square.
                final int size = Math.min(view.getWidth(), view.getHeight());
                final int left = (view.getWidth() - size) / 2;
                final int top = (view.getHeight() - size) / 2;
                outline.setRoundRect(left, top, left + size, top + size, corner);
            }
        });
    }

    static CoverView replace(ImageView icon) {
        ViewGroup parent = (ViewGroup) icon.getParent();
        final int index = parent.indexOfChild(icon);
        CoverView cover = new CoverView(icon);
        parent.removeViewAt(index);
        parent.addView(cover, index, icon.getLayoutParams());
        return cover;
    }

    boolean hasCover() {
        return hasCover;
    }

    void show(Bitmap cover) {
        hasCover = true;
        final int size = Math.min(cover.getWidth(), cover.getHeight());
        Bitmap square = Bitmap.createBitmap(
                cover, (cover.getWidth() - size) / 2, (cover.getHeight() - size) / 2, size, size);
        setScaleType(ScaleType.FIT_CENTER);
        setClipToOutline(true);
        setImageBitmap(square);
    }

    @Override
    public void setImageResource(int icon) {
        if (!hasCover) super.setImageResource(icon);
    }
}
