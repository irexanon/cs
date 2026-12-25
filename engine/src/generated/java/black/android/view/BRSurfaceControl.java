package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSurfaceControl {
  public static SurfaceControlStatic getWithException() {
    return CloneReflection.create(SurfaceControlStatic.class, null, true);
  }

  public static SurfaceControlStatic get() {
    return CloneReflection.create(SurfaceControlStatic.class, null, false);
  }

  public static SurfaceControlContext getWithException(final Object caller) {
    return CloneReflection.create(SurfaceControlContext.class, caller, true);
  }

  public static SurfaceControlContext get(final Object caller) {
    return CloneReflection.create(SurfaceControlContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SurfaceControlContext.class);
  }
}
