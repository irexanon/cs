package black.android.providers;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.provider.Settings$Secure")
public interface SettingsSecureStatic {
  @BFieldSetNotProcess
  void _set_sNameValueCache(final Object value);

  @BFieldCheckNotProcess
  Field _check_sNameValueCache();

  @BFieldNotProcess
  Object sNameValueCache();
}
