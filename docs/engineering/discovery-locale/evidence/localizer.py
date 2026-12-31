"""Run from the backend root, then run PublicContentLocalizerTimingTests. Generates isolated test copies."""
from pathlib import Path
import subprocess
p=next(Path('apps').rglob('PublicContentLocalizer.java'))
out=Path(str(p.parent).replace('/main/','/test/'))
for name,s in [('Before',subprocess.check_output(['git','show','2c7452ee:'+str(p)]).decode()),('After',p.read_text())]:
    s=s.replace('PublicContentLocalizer',name+'BenchLocalizer')
    s=s[:s.index('        boolean acquired=false;')]+'''        try { Thread.sleep(80); } catch (InterruptedException e) {Thread.currentThread().interrupt();}
        texts.keySet().forEach(k -> memory.put(k,"Hanok"));
        return Map.of(texts.keySet().iterator().next(),"Hanok");
    }
'''+s[s.index('    private void readCache'):]
    (out/(name+'BenchLocalizer.java')).write_text(s.replace('@Component',''))
(out/'PublicContentLocalizerTimingTests.java').write_text("""package com.yrootlab.onmaru.web.locale;
import java.util.*;
import static org.mockito.Mockito.*;
import org.springframework.beans.factory.ObjectProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
class PublicContentLocalizerTimingTests {
    @org.junit.jupiter.api.Test void compare() throws Exception {
        ObjectProvider<ObjectMapper> om=mock(ObjectProvider.class);
        when(om.getIfAvailable(any())).thenReturn(new ObjectMapper());
        var a=new BeforeBenchLocalizer(mock(ObjectProvider.class),null,null,om,java.time.Clock.systemUTC());
        var b=new AfterBenchLocalizer(mock(ObjectProvider.class),null,null,om,java.time.Clock.systemUTC());
        for(int i=-3;i<15;i++){
            var text=List.of("한옥"+i);
            for(int j=0;j<2;j++){
                boolean old=(i+j)%2==0;
                long start=System.nanoTime();
                var result=old?a.translate(text,"en",true):b.translate(text,"en",true);
                System.out.println("LOCALE,"+i+","+(old?"before":"after")+","+(System.nanoTime()-start));
                org.junit.jupiter.api.Assertions.assertEquals(old?1:0,result.size());
            }
            Thread.sleep(150);
            org.junit.jupiter.api.Assertions.assertEquals("Hanok",b.translate(text,"en",true).get(text.getFirst()));
        }
        b.stop();
    }
}
""")
p=next(Path('apps').rglob('JdbcDiscoveryReadStore.java'))
out=Path(str(p.parent).replace('/main/','/test/'))
out.mkdir(exist_ok=True,parents=True)
(out/'LegacyDiscoveryReadStore.java').write_text(subprocess.check_output(['git','show','2c7452ee:'+str(p)]).decode().replace('JdbcDiscoveryReadStore','LegacyDiscoveryReadStore'))
p=next(Path('apps').rglob('JdbcDiscoveryReadStoreTests.java'))
source=p.read_text().replace('JdbcDiscoveryReadStoreTests','DiscoveryTimingTests').replace('import java.util.Map;', 'import com.yrootlab.onmaru.persistence.catalog.discovery.LegacyDiscoveryReadStore;\nimport java.util.Map;')
source=source[:source.index('    private static String databaseUrl')]+Path(__file__).with_name('benchmark.java.txt').read_text()+source[source.index('    private static void seed'):]
p.with_name('DiscoveryTimingTests.java').write_text(source)
p.with_name('EmptyDiscoveryTimingTests.java').write_text(source.replace('DiscoveryTimingTests','EmptyDiscoveryTimingTests').replace('LIMIT 40"','LIMIT 0"').replace('old?80:0','0'))
