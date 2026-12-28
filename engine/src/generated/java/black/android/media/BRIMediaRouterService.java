package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMediaRouterService {
  public static IMediaRouterServiceStatic getWithException() {
    return CloneReflection.create(IMediaRouterServiceStatic.class, null, true);
  }

  public static IMediaRouterServiceStatic get() {
    return CloneReflection.create(IMediaRouterServiceStatic.class, null, false);
  }

  public static IMediaRouterServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IMediaRouterServiceContext.class, caller, true);
  }

  public static IMediaRouterServiceContext get(final Object caller) {
    return CloneReflection.create(IMediaRouterServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMediaRouterServiceContext.class);
  }
}
