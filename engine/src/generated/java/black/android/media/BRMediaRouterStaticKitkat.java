package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRMediaRouterStaticKitkat {
  public static MediaRouterStaticKitkatStatic getWithException() {
    return CloneReflection.create(MediaRouterStaticKitkatStatic.class, null, true);
  }

  public static MediaRouterStaticKitkatStatic get() {
    return CloneReflection.create(MediaRouterStaticKitkatStatic.class, null, false);
  }

  public static MediaRouterStaticKitkatContext getWithException(final Object caller) {
    return CloneReflection.create(MediaRouterStaticKitkatContext.class, caller, true);
  }

  public static MediaRouterStaticKitkatContext get(final Object caller) {
    return CloneReflection.create(MediaRouterStaticKitkatContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(MediaRouterStaticKitkatContext.class);
  }
}
