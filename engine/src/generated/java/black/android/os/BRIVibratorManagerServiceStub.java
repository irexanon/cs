package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVibratorManagerServiceStub {
  public static IVibratorManagerServiceStubStatic getWithException() {
    return CloneReflection.create(IVibratorManagerServiceStubStatic.class, null, true);
  }

  public static IVibratorManagerServiceStubStatic get() {
    return CloneReflection.create(IVibratorManagerServiceStubStatic.class, null, false);
  }

  public static IVibratorManagerServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IVibratorManagerServiceStubContext.class, caller, true);
  }

  public static IVibratorManagerServiceStubContext get(final Object caller) {
    return CloneReflection.create(IVibratorManagerServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVibratorManagerServiceStubContext.class);
  }
}
