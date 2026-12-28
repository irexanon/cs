package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVibratorService {
  public static IVibratorServiceStatic getWithException() {
    return CloneReflection.create(IVibratorServiceStatic.class, null, true);
  }

  public static IVibratorServiceStatic get() {
    return CloneReflection.create(IVibratorServiceStatic.class, null, false);
  }

  public static IVibratorServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IVibratorServiceContext.class, caller, true);
  }

  public static IVibratorServiceContext get(final Object caller) {
    return CloneReflection.create(IVibratorServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVibratorServiceContext.class);
  }
}
