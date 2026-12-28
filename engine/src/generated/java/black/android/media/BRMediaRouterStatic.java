package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRMediaRouterStatic {
  public static MediaRouterStaticStatic getWithException() {
    return CloneReflection.create(MediaRouterStaticStatic.class, null, true);
  }

  public static MediaRouterStaticStatic get() {
    return CloneReflection.create(MediaRouterStaticStatic.class, null, false);
  }

  public static MediaRouterStaticContext getWithException(final Object caller) {
    return CloneReflection.create(MediaRouterStaticContext.class, caller, true);
  }

  public static MediaRouterStaticContext get(final Object caller) {
    return CloneReflection.create(MediaRouterStaticContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(MediaRouterStaticContext.class);
  }
}
