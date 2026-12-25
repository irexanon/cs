package black.android.hardware.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIContextHubServiceStub {
  public static IContextHubServiceStubStatic getWithException() {
    return CloneReflection.create(IContextHubServiceStubStatic.class, null, true);
  }

  public static IContextHubServiceStubStatic get() {
    return CloneReflection.create(IContextHubServiceStubStatic.class, null, false);
  }

  public static IContextHubServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IContextHubServiceStubContext.class, caller, true);
  }

  public static IContextHubServiceStubContext get(final Object caller) {
    return CloneReflection.create(IContextHubServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IContextHubServiceStubContext.class);
  }
}
