"""Regression proof for the interaction of Ring/Bars with HMI+ 1.3 settings."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


PROOF = r'''package moi3.performance;
import java.util.*;
import java.lang.reflect.*;
public final class OptionalThemeProof {
    static void check(boolean value, String detail) { if(!value) throw new AssertionError(detail); }
    static void near(double a,double b) { check(Math.abs(a-b)<0.01,a+" != "+b); }
    static void put(Map<String,String> feed,String id,String value,String unit) {
        feed.put(id+".state","VALID");feed.put(id+".valid","true");feed.put(id+".supported","true");
        feed.put(id+".raw",value);feed.put(id+".unit",unit);feed.put(id+".count","1");
    }
    static ThemeData read(int kind,PerformancePage.PerformanceItem item) {
        ThemeData data=new ThemeData();
        check(ThemeReadings.fill(kind,item,data,TileText::text,new ThemePalette(),new ThemeReadings.State(),1000),"theme layout "+kind);
        return data;
    }
    static void layout(ThemeData d) {
        for(boolean bars:new boolean[]{false,true})for(int display=0;display<6;display++) {
            int width=new int[]{570,637,606,606,637,565}[display];
            ThemeScene scene=new ThemeScene();ThemePalette palette=new ThemePalette();
            if(bars)ThemeBars.build(scene,d,palette,TileText::text,width);else ThemeRing.build(scene,d,palette,TileText::text,width);
            if(d.layout==ThemeData.MONITOR&&!d.footer.isEmpty()){
                boolean shown=false;for(int i=0;i<scene.labelCount;i++)shown|=scene.labels[i].text.equals(d.footer);
                check(shown,"uptime remains visible in both monitor themes");
            }
            float[] fit=new float[4];ThemeFit.compute(width,500,120,display,bars,d.layout,true,fit);
            scene.transform(fit[0],fit[1],fit[2],fit[3]);check(scene.finite()&&scene.within(width,500,40),"scene fits display "+display);
        }
    }
    public static void main(String[] args)throws Exception {
        check(TileThemeSettings.tileTheme()==0&&TileThemeSettings.stateColors()==0,"default Standard and Traffic Light");
        Map<String,String> feed=new HashMap<>();feed.put("schema","1");feed.put("origin","HMI");
        put(feed,"sport.power","100","kW");put(feed,"rsi.engine.power","100","kW");
        put(feed,"dsi.vehicleSpeed","81","km/h");put(feed,"dsi.clusterSpeed","86","km/h");put(feed,"rpm","2850","1/min");
        put(feed,"oil","96","C");put(feed,"gearbox","82","C");put(feed,"coolant","90","C");
        LiveTileSource.dialFeed=feed;PerformancePage.values=PerformanceValues.fromFeed(feed,true);
        for(int mode=1;mode<=2;mode++) {
            TileThemeSettings.setTileTheme(mode);TileThemeSettings.setStateColors(1);
            TileThemeSettings.setPowerUnit(0);
            check(read(9,null).cell(0).unit.equals("kW"),"kW default");
            TileThemeSettings.setPowerUnit(1);
            for(int kind:new int[]{9,VehicleReadings.RSI_POWER}) {
                ThemeData power=read(kind,null);check(power.cell(0).unit.equals("hp"),"horsepower "+kind);
                near(power.cell(0).value,DisplayUnits.horsepower(100));near(power.cell(0).max,DisplayUnits.horsepower(300));
                layout(power);
            }
            check(read(VehicleReadings.REAL_SPEED,null).cell(0).text.equals("81"),"real dial");
            check(read(VehicleReadings.CLUSTER_SPEED,null).cell(0).text.equals("86"),"cluster dial");
            // The shift data adapter only reads shiftStage. The factory renderer is tested separately.
            Class<?> unsafeClass=Class.forName("sun.misc.Unsafe");Field field=unsafeClass.getDeclaredField("theUnsafe");field.setAccessible(true);
            PerformancePage.PerformanceItem item=(PerformancePage.PerformanceItem)unsafeClass.getMethod("allocateInstance",Class.class).invoke(field.get(null),PerformancePage.PerformanceItem.class);
            TileThemeSettings.setShiftSpeedSource(0);check(read(VehicleReadings.SHIFT_LIGHT,item).speedText.equals("81"),"shift real");
            TileThemeSettings.setShiftSpeedSource(1);check(read(VehicleReadings.SHIFT_LIGHT,item).speedText.equals("86"),"shift cluster");
            ThemeData temperatures=read(PerformancePage.TEMPERATURE_SUMMARY,null);
            check(temperatures.cell(0).unit.equals("\u00b0C"),"temperature fallback");layout(temperatures);
            TileThemeSettings.setLaunchSpeedSource(1);check(TileThemeSettings.launchSpeedKind()==VehicleReadings.CLUSTER_SPEED,"launch independent choice");
            check(TileThemeSettings.stateColors()==1,"state colors survive other settings");
        }
        ThemeData monitor=new ThemeData();monitor.begin(ThemeData.MONITOR,4);
        String[] metric={"CPU","Memory","Storage","HMI Java heap"};
        for(int i=0;i<4;i++){ThemeData.Cell cell=monitor.cell(i);cell.label=metric[i];cell.text="40";cell.value=40;cell.unit="%";cell.max=100;}
        monitor.footer="Uptime 02:16:51";layout(monitor);
        check(TileThemeSettings.reset(),"clear custom tile settings");
        check(TileThemeSettings.tileTheme()==0&&TileThemeSettings.stateColors()==0&&!TileThemeSettings.powerInHorsepower(),"theme and units reset");
        check(TileThemeSettings.shiftSpeedKind()==VehicleReadings.REAL_SPEED&&TileThemeSettings.launchSpeedKind()==VehicleReadings.REAL_SPEED,"speed choices reset");
        System.out.println("Optional theme regression proof passed");
    }
}'''


class OptionalThemeTest(unittest.TestCase):
    def test_theme_respects_speed_power_temperature_and_reset(self):
        candidate = os.environ.get('MOI3_NATIVE_SIMULATOR')
        if not candidate or not Path(candidate).is_file():
            self.skipTest('Set MOI3_NATIVE_SIMULATOR to the integrated simulator JAR')
        dump = Path(os.environ.get('MOI3_DUMP', 'C:/Cupra Dump' if os.name == 'nt' else '/mnt/c/Cupra Dump'))
        deps = [dump / p for p in ('vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar', 'lge/hmi/jar/MIBHMI-DSI.jar', 'vw/hmi/lib/osgi.jar')]
        cp = os.pathsep.join(map(str, [candidate, *deps]))
        with tempfile.TemporaryDirectory() as name:
            root = Path(name)
            java = root / 'OptionalThemeProof.java'
            java.write_text(PROOF, encoding='utf-8')
            subprocess.run(['javac', '--release', '8', '-encoding', 'UTF-8', '-cp', cp, '-d', name, str(java)], check=True)
            subprocess.run(['java', '-Xverify:all', '-Dmoi3.oncar=true', '-Dmoi3.tile.theme.file=' + str(root / 'tile-theme.properties'), '-cp', name + os.pathsep + cp, 'moi3.performance.OptionalThemeProof'], check=True)


if __name__ == '__main__':
    unittest.main()
