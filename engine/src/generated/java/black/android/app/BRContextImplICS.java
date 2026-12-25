package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContextImplICS {
  public static ContextImplICSStatic getWithException() {
    return CloneReflection.create(ContextImplICSStatic.class, null, true);
  }

  public static ContextImplICSStatic get() {
    return CloneReflection.create(ContextImplICSStatic.class, null, false);
  }

  public static ContextImplICSContext getWithException(final Object caller) {
    return CloneReflection.create(ContextImplICSContext.class, caller, true);
  }

  public static ContextImplICSContext get(final Object caller) {
    return CloneReflection.create(ContextImplICSContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContextImplICSContext.class);
  }
}
