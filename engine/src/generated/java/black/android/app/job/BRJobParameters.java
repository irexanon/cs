package black.android.app.job;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRJobParameters {
  public static JobParametersStatic getWithException() {
    return CloneReflection.create(JobParametersStatic.class, null, true);
  }

  public static JobParametersStatic get() {
    return CloneReflection.create(JobParametersStatic.class, null, false);
  }

  public static JobParametersContext getWithException(final Object caller) {
    return CloneReflection.create(JobParametersContext.class, caller, true);
  }

  public static JobParametersContext get(final Object caller) {
    return CloneReflection.create(JobParametersContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(JobParametersContext.class);
  }
}
