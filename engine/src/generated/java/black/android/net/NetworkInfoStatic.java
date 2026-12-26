package black.android.net;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BConstructorNotProcess;
import java.lang.String;

@BClassNameNotProcess("android.net.NetworkInfo")
public interface NetworkInfoStatic {
  @BConstructorNotProcess
  NetworkInfo _new(int int0, int int1, String String2, String String3);

  @BConstructorNotProcess
  NetworkInfo _new(int int0);
}
