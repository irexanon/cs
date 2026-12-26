package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadProviderClientRecordP {
  public static ActivityThreadProviderClientRecordPStatic getWithException() {
    return CloneReflection.create(ActivityThreadProviderClientRecordPStatic.class, null, true);
  }

  public static ActivityThreadProviderClientRecordPStatic get() {
    return CloneReflection.create(ActivityThreadProviderClientRecordPStatic.class, null, false);
  }

  public static ActivityThreadProviderClientRecordPContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordPContext.class, caller, true);
  }

  public static ActivityThreadProviderClientRecordPContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordPContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadProviderClientRecordPContext.class);
  }
}
