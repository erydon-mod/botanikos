package com.oliver.botanikos;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;

/** Run the selected test with the same class loading setup as Fabric Loader's JUnit adapter. */
public final class Launcher {
    public static void main(String[] args) throws ReflectiveOperationException {
        System.setProperty("fabric.development", "true");
        System.setProperty("fabric.unitTest", "true");
        ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[0]);
        loader.loadClass(Launcher.class.getName()).getMethod("run", String.class).invoke(null, args[0]);
    }

    // Both the bootstrap and the test must see Loader's transformed Minecraft classes.
    public static void run(String testClass) throws ReflectiveOperationException {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        new Botanikos().onInitialize();
        Class.forName(Launcher.class.getPackageName() + "." + testClass)
            .getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }
}
