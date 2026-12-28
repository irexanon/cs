package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVibratorManagerService {
  public static IVibratorManagerServiceStatic getWithException() {
    return CloneReflection.create(IVibratorManagerServiceStatic.class, null, true);
  }

  public static IVibratorManagerServiceStatic get() {
    return CloneReflection.create(IVibratorManagerServiceStatic.class, null, false);
  }

  public static IVibratorManagerServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IVibratorManagerServiceContext.class, caller, true);
  }

  public static IVibratorManagerServiceContext get(final Object caller) {
    return CloneReflection.create(IVibratorManagerServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVibratorManagerServiceContext.class);
  }
}
