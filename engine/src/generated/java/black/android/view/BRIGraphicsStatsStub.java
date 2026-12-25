package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIGraphicsStatsStub {
  public static IGraphicsStatsStubStatic getWithException() {
    return CloneReflection.create(IGraphicsStatsStubStatic.class, null, true);
  }

  public static IGraphicsStatsStubStatic get() {
    return CloneReflection.create(IGraphicsStatsStubStatic.class, null, false);
  }

  public static IGraphicsStatsStubContext getWithException(final Object caller) {
    return CloneReflection.create(IGraphicsStatsStubContext.class, caller, true);
  }

  public static IGraphicsStatsStubContext get(final Object caller) {
    return CloneReflection.create(IGraphicsStatsStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IGraphicsStatsStubContext.class);
  }
}
