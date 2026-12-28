package black.android.os.mount;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMountService {
  public static IMountServiceStatic getWithException() {
    return CloneReflection.create(IMountServiceStatic.class, null, true);
  }

  public static IMountServiceStatic get() {
    return CloneReflection.create(IMountServiceStatic.class, null, false);
  }

  public static IMountServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IMountServiceContext.class, caller, true);
  }

  public static IMountServiceContext get(final Object caller) {
    return CloneReflection.create(IMountServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMountServiceContext.class);
  }
}
