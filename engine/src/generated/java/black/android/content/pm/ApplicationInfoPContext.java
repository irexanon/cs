package black.android.content.pm;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.Void;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.pm.ApplicationInfo")
public interface ApplicationInfoPContext {
  @BMethodCheckNotProcess
  Method _check_setHiddenApiEnforcementPolicy(int int0);

  Void setHiddenApiEnforcementPolicy(int int0);

  @BFieldSetNotProcess
  void _set_splitClassLoaderNames(final Object value);

  @BFieldCheckNotProcess
  Field _check_splitClassLoaderNames();

  @BFieldNotProcess
  String[] splitClassLoaderNames();
}
