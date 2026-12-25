package black.android.app.role;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIRoleManagerStub {
  public static IRoleManagerStubStatic getWithException() {
    return CloneReflection.create(IRoleManagerStubStatic.class, null, true);
  }

  public static IRoleManagerStubStatic get() {
    return CloneReflection.create(IRoleManagerStubStatic.class, null, false);
  }

  public static IRoleManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IRoleManagerStubContext.class, caller, true);
  }

  public static IRoleManagerStubContext get(final Object caller) {
    return CloneReflection.create(IRoleManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IRoleManagerStubContext.class);
  }
}
