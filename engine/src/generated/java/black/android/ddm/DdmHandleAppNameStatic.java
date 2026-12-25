package black.android.ddm;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.String;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.ddm.DdmHandleAppName")
public interface DdmHandleAppNameStatic {
  @BMethodCheckNotProcess
  Method _check_setAppName(String String0, int i);

  Void setAppName(String String0, int i);
}
