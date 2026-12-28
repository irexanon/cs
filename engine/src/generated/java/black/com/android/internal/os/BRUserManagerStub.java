package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRUserManagerStub {
  public static UserManagerStubStatic getWithException() {
    return CloneReflection.create(UserManagerStubStatic.class, null, true);
  }

  public static UserManagerStubStatic get() {
    return CloneReflection.create(UserManagerStubStatic.class, null, false);
  }

  public static UserManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(UserManagerStubContext.class, caller, true);
  }

  public static UserManagerStubContext get(final Object caller) {
    return CloneReflection.create(UserManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(UserManagerStubContext.class);
  }
}
