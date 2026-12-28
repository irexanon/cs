package black.android.os.mount;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMountServiceStub {
  public static IMountServiceStubStatic getWithException() {
    return CloneReflection.create(IMountServiceStubStatic.class, null, true);
  }

  public static IMountServiceStubStatic get() {
    return CloneReflection.create(IMountServiceStubStatic.class, null, false);
  }

  public static IMountServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IMountServiceStubContext.class, caller, true);
  }

  public static IMountServiceStubContext get(final Object caller) {
    return CloneReflection.create(IMountServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMountServiceStubContext.class);
  }
}
