package black.android.providers;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.provider.Settings$NameValueCache")
public interface SettingsNameValueCacheOreoContext {
  @BFieldSetNotProcess
  void _set_mProviderHolder(final Object value);

  @BFieldCheckNotProcess
  Field _check_mProviderHolder();

  @BFieldNotProcess
  Object mProviderHolder();
}
