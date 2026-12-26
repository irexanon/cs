package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAutoFillManagerStub {
  public static IAutoFillManagerStubStatic getWithException() {
    return CloneReflection.create(IAutoFillManagerStubStatic.class, null, true);
  }

  public static IAutoFillManagerStubStatic get() {
    return CloneReflection.create(IAutoFillManagerStubStatic.class, null, false);
  }

  public static IAutoFillManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAutoFillManagerStubContext.class, caller, true);
  }

  public static IAutoFillManagerStubContext get(final Object caller) {
    return CloneReflection.create(IAutoFillManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAutoFillManagerStubContext.class);
  }
}
