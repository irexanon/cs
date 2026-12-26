package black.com.android.internal.appwidget;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAppWidgetServiceStub {
  public static IAppWidgetServiceStubStatic getWithException() {
    return CloneReflection.create(IAppWidgetServiceStubStatic.class, null, true);
  }

  public static IAppWidgetServiceStubStatic get() {
    return CloneReflection.create(IAppWidgetServiceStubStatic.class, null, false);
  }

  public static IAppWidgetServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAppWidgetServiceStubContext.class, caller, true);
  }

  public static IAppWidgetServiceStubContext get(final Object caller) {
    return CloneReflection.create(IAppWidgetServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAppWidgetServiceStubContext.class);
  }
}
