package black.android.net.wifi;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.net.wifi.WifiScanner")
public interface WifiScannerStatic {
  @BFieldSetNotProcess
  void _set_GET_AVAILABLE_CHANNELS_EXTRA(final Object value);

  @BFieldCheckNotProcess
  Field _check_GET_AVAILABLE_CHANNELS_EXTRA();

  @BFieldNotProcess
  String GET_AVAILABLE_CHANNELS_EXTRA();
}
