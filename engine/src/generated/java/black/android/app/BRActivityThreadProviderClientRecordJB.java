package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadProviderClientRecordJB {
  public static ActivityThreadProviderClientRecordJBStatic getWithException() {
    return CloneReflection.create(ActivityThreadProviderClientRecordJBStatic.class, null, true);
  }

  public static ActivityThreadProviderClientRecordJBStatic get() {
    return CloneReflection.create(ActivityThreadProviderClientRecordJBStatic.class, null, false);
  }

  public static ActivityThreadProviderClientRecordJBContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordJBContext.class, caller, true);
  }

  public static ActivityThreadProviderClientRecordJBContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadProviderClientRecordJBContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadProviderClientRecordJBContext.class);
  }
}
