package moi3.desktop;

import de.vw.mib.app.appadapter.AppAdapterSystemServices;
import de.vw.mib.appadapter.seat_homescreen.services.TileServiceAPIListenerImpl;
import de.vw.mib.asl.clientapi.homescreen2.seat.HomescreenSeatApi;
import de.vw.mib.asl.clientapi.homescreen2.seat.TileContainerSeat;
import de.vw.mib.asl.clientapi.homescreen2.seat.TileContainerSeat_Builder;
import de.vw.mib.cio.CioDictionary;
import de.vw.mib.cio.CioIntent;
import moi3.performance.HostedTileSkin;
import moi3.performance.NativePerformance;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/** Project the stored Home configuration for the factory listener. Never write it back. */
public final class HomeSkinFallback {
    // Both the Home listener and the module pump run on the factory HMI event thread.
    private static final Map<TileServiceAPIListenerImpl, Presentation> homes = new WeakHashMap<>();

    private HomeSkinFallback() {}

    public static TileContainerSeat.List present(TileServiceAPIListenerImpl home, boolean valid, TileContainerSeat.List saved) {
        if (!valid || saved == null) {
            homes.remove(home);
            return saved;
        }
        AppAdapterSystemServices services = home.apiConnectorFactoryBundle.getAppAdapterSystemServices();
        int skin = HostedTileSkin.active(services.getConfigurationManager());
        Presentation result = new Presentation(skin, saved);
        if (!saved.isEmpty() && !HostedTileSkin.supportsTiles(skin)) applyStockFallbacks(services, saved, result);
        homes.put(home, result);
        return result.tiles;
    }

    private static void applyStockFallbacks(AppAdapterSystemServices services, TileContainerSeat.List saved,
                                            Presentation result) {
        CioDictionary dictionary = services.getCioDictionary();
        HomescreenSeatApi api = services.getASLClientAPIRegistry().getAPI(HomescreenSeatApi.class, 0);
        if (dictionary == null || api == null) {
            result.waitingForStock = true;
            return;
        }
        CioIntent[] intents = dictionary.getCioIntents("CreateHostedApp", "SEATTile");
        if (intents == null) {
            result.waitingForStock = true;
            return;
        }
        TileContainerSeat[] projected = null;
        for (int i = 0; i < saved.size(); i++) {
            TileContainerSeat tile = saved.get(i);
            int slot = tile.getPosition();
            long identity = tile.getCioIntentId();
            if (!NativePerformance.isCustomTile(dictionary.getCioIntent(identity), slot, identity)) continue;
            CioIntent stock = TileExtender.availableIntent(intents, "SEAT-CarTile_" + slot);
            if (stock == null) {
                // Registration can lag behind Home startup. The custom gate
                // refuses entry while we wait for the real stock intent.
                result.waitingForStock = true;
                continue;
            }
            if (projected == null) projected = saved.toArray().clone();
            TileContainerSeat_Builder builder = api.factory().createTileContainerSeat_Builder();
            projected[i] = builder.copy(tile).setCioIntentId(stock.getCioIntentId()).setPage(0).createTileContainerSeat();
        }
        if (projected != null) {
            result.tiles = api.factory().createTileContainerSeat_Builder().createTileContainerSeatList(projected);
        }
    }

    /** Rebind against the current profile when a skin change finishes or stock CIOs become ready. */
    static void refresh() {
        for (TileServiceAPIListenerImpl home : new ArrayList<>(homes.keySet())) {
            if (home == null) continue;
            Presentation shown = homes.get(home);
            AppAdapterSystemServices services = home.apiConnectorFactoryBundle.getAppAdapterSystemServices();
            int skin = HostedTileSkin.active(services.getConfigurationManager());
            if (skin == HostedTileSkin.UNKNOWN || (skin == shown.skin && !shown.waitingForStock)) continue;
            HomescreenSeatApi api = services.getASLClientAPIRegistry().getAPI(HomescreenSeatApi.class, 0);
            if (api == null || !api.attributes().isHomescreenSeatValid()) continue;
            TileContainerSeat.List current = api.attributes().getHomescreenSeat();
            if (current != null && !current.isEmpty()) home.updateHomescreenSeat(true, current);
        }
    }

    static void appendStatus(StringBuilder status) {
        for (Presentation shown : homes.values()) {
            status.append("presentedSkin=").append(shown.skin)
                .append(" waitingForStock=").append(shown.waitingForStock).append('\n');
            for (TileContainerSeat tile : shown.tiles.toArray()) {
                status.append("presentedSlot=").append(tile.getPosition())
                    .append(" cio=").append(tile.getCioIntentId())
                    .append(" page=").append(tile.getPage()).append('\n');
            }
        }
    }

    private static final class Presentation {
        final int skin;
        TileContainerSeat.List tiles;
        boolean waitingForStock;

        Presentation(int skin, TileContainerSeat.List saved) {
            this.skin = skin;
            tiles = saved;
        }
    }
}
