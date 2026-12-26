package black.android.permission;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPermissionManagerStub {
  public static IPermissionManagerStubStatic getWithException() {
    return CloneReflection.create(IPermissionManagerStubStatic.class, null, true);
  }

  public static IPermissionManagerStubStatic get() {
    return CloneReflection.create(IPermissionManagerStubStatic.class, null, false);
  }

  public static IPermissionManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IPermissionManagerStubContext.class, caller, true);
  }

  public static IPermissionManagerStubContext get(final Object caller) {
    return CloneReflection.create(IPermissionManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPermissionManagerStubContext.class);
  }
}
