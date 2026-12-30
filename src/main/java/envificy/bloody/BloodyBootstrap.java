package envificy.bloody;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.Objects;

/** Carga el datapack incluido en el jar (cielo rojo y bioma de sangre). */
public final class BloodyBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY, event -> {
            try {
                var uri = Objects.requireNonNull(BloodyBootstrap.class.getResource("/datapack")).toURI();
                event.registrar().discoverPack(uri, "luna");
            } catch (URISyntaxException | IOException e) {
                throw new IllegalStateException("No se pudo cargar el datapack de Bloody and Armors", e);
            }
        });
    }
}
