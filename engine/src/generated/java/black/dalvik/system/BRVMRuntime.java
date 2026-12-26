package black.dalvik.system;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRVMRuntime {
  public static VMRuntimeStatic getWithException() {
    return CloneReflection.create(VMRuntimeStatic.class, null, true);
  }

  public static VMRuntimeStatic get() {
    return CloneReflection.create(VMRuntimeStatic.class, null, false);
  }

  public static VMRuntimeContext getWithException(final Object caller) {
    return CloneReflection.create(VMRuntimeContext.class, caller, true);
  }

  public static VMRuntimeContext get(final Object caller) {
    return CloneReflection.create(VMRuntimeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(VMRuntimeContext.class);
  }
}
