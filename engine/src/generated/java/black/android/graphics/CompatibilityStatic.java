package black.android.graphics;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.graphics.Compatibility")
public interface CompatibilityStatic {
  @BMethodCheckNotProcess
  Method _check_setTargetSdkVersion(int targetSdkVersion);

  Void setTargetSdkVersion(int targetSdkVersion);
}
