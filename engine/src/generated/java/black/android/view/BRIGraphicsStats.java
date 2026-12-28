package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIGraphicsStats {
  public static IGraphicsStatsStatic getWithException() {
    return CloneReflection.create(IGraphicsStatsStatic.class, null, true);
  }

  public static IGraphicsStatsStatic get() {
    return CloneReflection.create(IGraphicsStatsStatic.class, null, false);
  }

  public static IGraphicsStatsContext getWithException(final Object caller) {
    return CloneReflection.create(IGraphicsStatsContext.class, caller, true);
  }

  public static IGraphicsStatsContext get(final Object caller) {
    return CloneReflection.create(IGraphicsStatsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IGraphicsStatsContext.class);
  }
}
