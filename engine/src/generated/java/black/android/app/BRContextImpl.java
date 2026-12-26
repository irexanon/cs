package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContextImpl {
  public static ContextImplStatic getWithException() {
    return CloneReflection.create(ContextImplStatic.class, null, true);
  }

  public static ContextImplStatic get() {
    return CloneReflection.create(ContextImplStatic.class, null, false);
  }

  public static ContextImplContext getWithException(final Object caller) {
    return CloneReflection.create(ContextImplContext.class, caller, true);
  }

  public static ContextImplContext get(final Object caller) {
    return CloneReflection.create(ContextImplContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContextImplContext.class);
  }
}
