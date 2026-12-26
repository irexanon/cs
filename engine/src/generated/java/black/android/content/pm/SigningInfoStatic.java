package black.android.content.pm;

import android.content.pm.PackageParser;
import android.content.pm.SigningInfo;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BConstructorNotProcess;

@BClassNameNotProcess("android.content.pm.SigningInfo")
public interface SigningInfoStatic {
  @BConstructorNotProcess
  SigningInfo _new(PackageParser.SigningDetails SigningDetails0);
}
