package black.android.app;

import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.ProviderInfo;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.app.ActivityThread$AppBindData")
public interface ActivityThreadAppBindDataContext {
  @BFieldSetNotProcess
  void _set_appInfo(final Object value);

  @BFieldCheckNotProcess
  Field _check_appInfo();

  @BFieldNotProcess
  ApplicationInfo appInfo();

  @BFieldSetNotProcess
  void _set_info(final Object value);

  @BFieldCheckNotProcess
  Field _check_info();

  @BFieldNotProcess
  Object info();

  @BFieldSetNotProcess
  void _set_instrumentationName(final Object value);

  @BFieldCheckNotProcess
  Field _check_instrumentationName();

  @BFieldNotProcess
  ComponentName instrumentationName();

  @BFieldSetNotProcess
  void _set_processName(final Object value);

  @BFieldCheckNotProcess
  Field _check_processName();

  @BFieldNotProcess
  String processName();

  @BFieldSetNotProcess
  void _set_providers(final Object value);

  @BFieldCheckNotProcess
  Field _check_providers();

  @BFieldNotProcess
  List<ProviderInfo> providers();
}
