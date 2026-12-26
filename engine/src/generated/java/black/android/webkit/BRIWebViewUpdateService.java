package black.android.webkit;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWebViewUpdateService {
  public static IWebViewUpdateServiceStatic getWithException() {
    return CloneReflection.create(IWebViewUpdateServiceStatic.class, null, true);
  }

  public static IWebViewUpdateServiceStatic get() {
    return CloneReflection.create(IWebViewUpdateServiceStatic.class, null, false);
  }

  public static IWebViewUpdateServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IWebViewUpdateServiceContext.class, caller, true);
  }

  public static IWebViewUpdateServiceContext get(final Object caller) {
    return CloneReflection.create(IWebViewUpdateServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWebViewUpdateServiceContext.class);
  }
}
