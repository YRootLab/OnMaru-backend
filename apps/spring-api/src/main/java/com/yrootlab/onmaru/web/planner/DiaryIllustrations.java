package com.yrootlab.onmaru.web.planner;

import java.util.*;
import java.io.*;
import javax.imageio.ImageIO;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

// Only the curated public sheet is cached here. Private artwork never enters this map.
@RestController
public class DiaryIllustrations {
    static final String PREFIX="/api/v1/planner/illustrations/v1/";
    static final List<String> THEMES=List.of("garden","hanok","gate","market");
    static boolean approved(String path){
        return path.startsWith(PREFIX)&&THEMES.contains(path.substring(PREFIX.length()));
    }
    private static class Catalog {
        static final Map<String,byte[]> IMAGES=load();
        static Map<String,byte[]> load(){
            try(var in=DiaryIllustrations.class.getResourceAsStream("/planner/diary-v1.png")){
                var sheet=ImageIO.read(Objects.requireNonNull(in));
                int w=sheet.getWidth()/2,h=sheet.getHeight()/2;
                var images=new HashMap<String,byte[]>();
                for(int i=0;i<4;i++){
                    var bytes=new ByteArrayOutputStream();
                    ImageIO.write(sheet.getSubimage(i%2*w,i/2*h,w,h),"png",bytes);
                    images.put(THEMES.get(i),bytes.toByteArray());
                }
                return Map.copyOf(images);
            }catch(IOException ex){throw new UncheckedIOException(ex);}
        }
    }
    @GetMapping(PREFIX+"{theme}")
    public ResponseEntity<byte[]> image(@PathVariable String theme){
        if(!THEMES.contains(theme))return ResponseEntity.notFound().build();
        return ResponseEntity.ok().header("Cache-Control","public, max-age=31536000, immutable")
            .eTag("\"diary-v1-"+theme+"\"").contentType(MediaType.IMAGE_PNG).body(Catalog.IMAGES.get(theme));
    }
}
