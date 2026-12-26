package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadProviderClientRecord {
  public static ActivityThreadProviderClientRecordStatic getWithException() {
    return CloneReflection.create(ActivityThreadProviderClientRecordStatic.class, null, true);
  }

  public static ActivityThreadProviderClientRecordStatic get() {
    return CloneReflection.create(ActivityThreadProviderClientRecordStatic.class, null, false);
  }

  public static ActivityThreadProviderClientRecordContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordContext.class, caller, true);
  }

  public static ActivityThreadProviderClientRecordContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadProviderClientRecordContext.class);
  }
}
