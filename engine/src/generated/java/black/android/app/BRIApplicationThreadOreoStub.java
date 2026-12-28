package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIApplicationThreadOreoStub {
  public static IApplicationThreadOreoStubStatic getWithException() {
    return CloneReflection.create(IApplicationThreadOreoStubStatic.class, null, true);
  }

  public static IApplicationThreadOreoStubStatic get() {
    return CloneReflection.create(IApplicationThreadOreoStubStatic.class, null, false);
  }

  public static IApplicationThreadOreoStubContext getWithException(final Object caller) {
    return CloneReflection.create(IApplicationThreadOreoStubContext.class, caller, true);
  }

  public static IApplicationThreadOreoStubContext get(final Object caller) {
    return CloneReflection.create(IApplicationThreadOreoStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IApplicationThreadOreoStubContext.class);
  }
}
