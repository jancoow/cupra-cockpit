package moi3.trip;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Copies recorded trips to a USB stick, only when its owner created the folder "HMI+ Trips" in the root.
 * Trips contain routes, so nothing is written to a stick without that folder. Files on the stick are never deleted.
 */
final class TripExport {
    static final String FOLDER="HMI+ Trips",OBSERVATIONS="observations";
    private static final Pattern MOUNT=Pattern.compile("/tmp/USB/PORT[0-9]{1,3}/PART[0-9]{1,3}");
    private static final Pattern TRIP=Pattern.compile("trip-[0-9]+\\.(tsv|properties)"),OBSERVATION=Pattern.compile("observations-[A-Za-z0-9-]+\\.(tsv|mp4)");
    private final Path root,trips,observations;

    TripExport(Path root,Path trips,Path observations){this.root=root;this.trips=trips;this.observations=observations;}

    /** Returns the number of files copied. An unwritable or removed stick is skipped and tried again next time. */
    int run(){return run(null);}
    /** skip: a trip that is left out this time, or null. */
    int run(String skip) {
        int copied=0;
        for(Path mount:mounts()) {
            Path folder=mount.resolve(FOLDER);
            if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))continue;
            try {
                copied+=copy(trips,folder,TRIP,skip);
                if(Files.isDirectory(observations,LinkOption.NOFOLLOW_LINKS)) {
                    Path target=folder.resolve(OBSERVATIONS);
                    if(!Files.isDirectory(target,LinkOption.NOFOLLOW_LINKS))Files.createDirectory(target);
                    copied+=copy(observations,target,OBSERVATION,null);
                }
            }catch(IOException|DirectoryIteratorException|SecurityException error){System.err.println("[TRIP LOG] export failed: "+error);}
        }
        return copied;
    }
    private List<Path> mounts() {
        List<Path> result=new ArrayList<Path>();
        try {
            for(String line:Files.readAllLines(root.resolve("proc/mounts"),StandardCharsets.ISO_8859_1)) {
                String[] fields=line.split(" ");
                if(fields.length<4||!fields[0].matches("/dev/(block/)?sd[a-z]{1,2}[0-9]{1,2}")||!MOUNT.matcher(fields[1]).matches())continue;
                if(Arrays.asList(fields[3].split(",")).contains("rw"))result.add(root.resolve(fields[1].substring(1)));
            }
        }catch(IOException|SecurityException unavailable){}
        return result;
    }
    /** Trip files only grow and summaries change size or time, so both are compared to find changed files. */
    private static int copy(Path from,Path to,Pattern names,String skip)throws IOException {
        int copied=0;
        if(!Files.isDirectory(from,LinkOption.NOFOLLOW_LINKS))return 0;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(from)) {
            for(Path file:files) {
                String name=file.getFileName().toString();
                if(skip!=null&&name.startsWith(skip+"."))continue;
                if(!names.matcher(name).matches()||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))continue;
                Path target=to.resolve(name);
                if(Files.exists(target,LinkOption.NOFOLLOW_LINKS)&&(!Files.isRegularFile(target,LinkOption.NOFOLLOW_LINKS)||same(file,target)))continue;
                Path temporary=to.resolve(name+".tmp");
                Files.copy(file,temporary,StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);
                copied++;
            }
        }
        return copied;
    }
    private static boolean same(Path a,Path b)throws IOException {
        return Files.size(a)==Files.size(b)&&(a.toString().matches(".*\\.(tsv|mp4)")||Arrays.equals(Files.readAllBytes(a),Files.readAllBytes(b)));
    }
}
