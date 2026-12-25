package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILauncherApps {
  public static ILauncherAppsStatic getWithException() {
    return CloneReflection.create(ILauncherAppsStatic.class, null, true);
  }

  public static ILauncherAppsStatic get() {
    return CloneReflection.create(ILauncherAppsStatic.class, null, false);
  }

  public static ILauncherAppsContext getWithException(final Object caller) {
    return CloneReflection.create(ILauncherAppsContext.class, caller, true);
  }

  public static ILauncherAppsContext get(final Object caller) {
    return CloneReflection.create(ILauncherAppsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILauncherAppsContext.class);
  }
}
