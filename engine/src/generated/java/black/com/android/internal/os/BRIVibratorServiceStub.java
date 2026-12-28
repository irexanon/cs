package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVibratorServiceStub {
  public static IVibratorServiceStubStatic getWithException() {
    return CloneReflection.create(IVibratorServiceStubStatic.class, null, true);
  }

  public static IVibratorServiceStubStatic get() {
    return CloneReflection.create(IVibratorServiceStubStatic.class, null, false);
  }

  public static IVibratorServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IVibratorServiceStubContext.class, caller, true);
  }

  public static IVibratorServiceStubContext get(final Object caller) {
    return CloneReflection.create(IVibratorServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVibratorServiceStubContext.class);
  }
}
