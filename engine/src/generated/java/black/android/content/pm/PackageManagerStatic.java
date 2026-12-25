package black.android.content.pm;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.pm.PackageManager")
public interface PackageManagerStatic {
  @BMethodCheckNotProcess
  Method _check_disableApplicationInfoCache();

  Void disableApplicationInfoCache();
}
