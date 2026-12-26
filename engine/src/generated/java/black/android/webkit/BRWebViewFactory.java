package black.android.webkit;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWebViewFactory {
  public static WebViewFactoryStatic getWithException() {
    return CloneReflection.create(WebViewFactoryStatic.class, null, true);
  }

  public static WebViewFactoryStatic get() {
    return CloneReflection.create(WebViewFactoryStatic.class, null, false);
  }

  public static WebViewFactoryContext getWithException(final Object caller) {
    return CloneReflection.create(WebViewFactoryContext.class, caller, true);
  }

  public static WebViewFactoryContext get(final Object caller) {
    return CloneReflection.create(WebViewFactoryContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WebViewFactoryContext.class);
  }
}
