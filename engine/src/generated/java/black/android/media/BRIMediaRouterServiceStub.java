package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMediaRouterServiceStub {
  public static IMediaRouterServiceStubStatic getWithException() {
    return CloneReflection.create(IMediaRouterServiceStubStatic.class, null, true);
  }

  public static IMediaRouterServiceStubStatic get() {
    return CloneReflection.create(IMediaRouterServiceStubStatic.class, null, false);
  }

  public static IMediaRouterServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IMediaRouterServiceStubContext.class, caller, true);
  }

  public static IMediaRouterServiceStubContext get(final Object caller) {
    return CloneReflection.create(IMediaRouterServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMediaRouterServiceStubContext.class);
  }
}
