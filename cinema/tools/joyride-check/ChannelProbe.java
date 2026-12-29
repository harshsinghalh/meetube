import inc.fun.joyride.skydive.ChannelPacket;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Feed synthetic packets into the release class, preserving the borrowed buffer position. */
public final class ChannelProbe {
    public static void main(String[] args) throws Exception {
        try (var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.US_ASCII))) {
            for (String line; (line = in.readLine()) != null; ) {
                byte[] bytes = Base64.getDecoder().decode(line);
                ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length+1);
                buffer.put((byte)0).put(bytes).flip().position(1);
                String result = ChannelPacket.INSTANCE.text(buffer);
                if (buffer.position()!=1) throw new AssertionError("Changed receive buffer");
                System.out.println(result==null ? "-" :
                    Base64.getEncoder().encodeToString(result.getBytes(StandardCharsets.UTF_8)));
            }
        }
    }
}
