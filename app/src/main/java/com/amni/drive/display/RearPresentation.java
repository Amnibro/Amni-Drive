package com.amni.drive.display;
import android.app.Presentation;
import android.content.Context;
import android.os.Bundle;
import android.view.Display;
import android.view.View;
import java.util.function.Function;
public final class RearPresentation extends Presentation {
    private final Function<Context, View> createContent;
    private final Runnable onRelease;
    public RearPresentation(Context context, Display display, Function<Context, View> createContent, Runnable onRelease) {
        super(context, display);
        this.createContent = createContent;
        this.onRelease = onRelease;
    }
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(createContent.apply(getContext()));
        setCancelable(false);
    }
    @Override public void dismiss() {
        if (onRelease != null) { try { onRelease.run(); } catch (Throwable ignored) {} }
        super.dismiss();
    }
}
