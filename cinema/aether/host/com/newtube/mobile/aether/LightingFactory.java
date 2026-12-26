package com.newtube.mobile.aether;

import android.app.Application;
import androidx.core.app.CoreComponentFactory;

/** AETHER components expect their own Application, including on a cold widget launch. */
public final class LightingFactory extends CoreComponentFactory {
    @Override public Application instantiateApplication(ClassLoader loader, String name)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        return super.instantiateApplication(loader, Application.getProcessName().endsWith(":aether")
                ? "app.aether.AetherApp" : name);
    }
}
