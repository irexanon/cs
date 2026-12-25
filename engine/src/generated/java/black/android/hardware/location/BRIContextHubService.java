package black.android.hardware.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIContextHubService {
  public static IContextHubServiceStatic getWithException() {
    return CloneReflection.create(IContextHubServiceStatic.class, null, true);
  }

  public static IContextHubServiceStatic get() {
    return CloneReflection.create(IContextHubServiceStatic.class, null, false);
  }

  public static IContextHubServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IContextHubServiceContext.class, caller, true);
  }

  public static IContextHubServiceContext get(final Object caller) {
    return CloneReflection.create(IContextHubServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IContextHubServiceContext.class);
  }
}
