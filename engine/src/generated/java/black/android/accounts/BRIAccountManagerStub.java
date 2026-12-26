package black.android.accounts;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAccountManagerStub {
  public static IAccountManagerStubStatic getWithException() {
    return CloneReflection.create(IAccountManagerStubStatic.class, null, true);
  }

  public static IAccountManagerStubStatic get() {
    return CloneReflection.create(IAccountManagerStubStatic.class, null, false);
  }

  public static IAccountManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAccountManagerStubContext.class, caller, true);
  }

  public static IAccountManagerStubContext get(final Object caller) {
    return CloneReflection.create(IAccountManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAccountManagerStubContext.class);
  }
}
