package black.android.webkit;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.webkit.IWebViewUpdateService")
public interface IWebViewUpdateServiceContext {
  @BMethodCheckNotProcess
  Method _check_getCurrentWebViewPackageName();

  String getCurrentWebViewPackageName();

  @BMethodCheckNotProcess
  Method _check_waitForAndGetProvider();

  Object waitForAndGetProvider();
}
