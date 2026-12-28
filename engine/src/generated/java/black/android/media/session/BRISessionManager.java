package black.android.media.session;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISessionManager {
  public static ISessionManagerStatic getWithException() {
    return CloneReflection.create(ISessionManagerStatic.class, null, true);
  }

  public static ISessionManagerStatic get() {
    return CloneReflection.create(ISessionManagerStatic.class, null, false);
  }

  public static ISessionManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ISessionManagerContext.class, caller, true);
  }

  public static ISessionManagerContext get(final Object caller) {
    return CloneReflection.create(ISessionManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISessionManagerContext.class);
  }
}
