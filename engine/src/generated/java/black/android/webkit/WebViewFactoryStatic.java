package black.android.webkit;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.webkit.WebViewFactory")
public interface WebViewFactoryStatic {
  @BMethodCheckNotProcess
  Method _check_getUpdateService();

  Object getUpdateService();

  @BFieldSetNotProcess
  void _set_sWebViewSupported(final Object value);

  @BFieldCheckNotProcess
  Field _check_sWebViewSupported();

  @BFieldNotProcess
  Boolean sWebViewSupported();
}
