package black.android.os;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.String;
import java.lang.Void;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.os.Process")
public interface ProcessStatic {
  @BMethodCheckNotProcess
  Method _check_setArgV0(String String0);

  Void setArgV0(String String0);
}
