package moi3.datamonitor;
import de.vw.mib.app.appadapter.*;
import de.vw.mib.app.appadapter.modelapi.ModelApiService;
import de.vw.mib.cio.*;
/** Framework owns start/stop and hosting; this screen has no vehicle command API. */
public final class NativeCarScreenAdapter extends AbstractAppAdapter implements CioExecutor {
 public NativeCarScreenAdapter(AppAdapterSystemServices s){super(s);}
 public CioExecutor getCioExecutor(){return this;}
 public ModelApiService[] getModelApiServices(){return new ModelApiService[0];}
 public void init(int id,String name){}public void start(){}public void ready(){}public void stop(){}
 public void execute(ContentInformationObject c,CioActionParameters p){}
 // Static assembly CIO registration: false approves; true declines.
 public boolean onCioIntentRegistration(ContentInformationObject c){return false;}
}
