package black.android.app.job;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRJobInfo {
  public static JobInfoStatic getWithException() {
    return CloneReflection.create(JobInfoStatic.class, null, true);
  }

  public static JobInfoStatic get() {
    return CloneReflection.create(JobInfoStatic.class, null, false);
  }

  public static JobInfoContext getWithException(final Object caller) {
    return CloneReflection.create(JobInfoContext.class, caller, true);
  }

  public static JobInfoContext get(final Object caller) {
    return CloneReflection.create(JobInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(JobInfoContext.class);
  }
}
