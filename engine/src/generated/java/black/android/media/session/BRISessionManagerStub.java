package black.android.media.session;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISessionManagerStub {
  public static ISessionManagerStubStatic getWithException() {
    return CloneReflection.create(ISessionManagerStubStatic.class, null, true);
  }

  public static ISessionManagerStubStatic get() {
    return CloneReflection.create(ISessionManagerStubStatic.class, null, false);
  }

  public static ISessionManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(ISessionManagerStubContext.class, caller, true);
  }

  public static ISessionManagerStubContext get(final Object caller) {
    return CloneReflection.create(ISessionManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISessionManagerStubContext.class);
  }
}
