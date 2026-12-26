package tr.com.fsconnect.ilaclama

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import java.net.URI

fun Style.mahalleSinirlariniEkle() {
    val sourceId = "mahalle-sinirlari-source"
    val layerId = "mahalle-sinirlari-layer"

    if (getSource(sourceId) == null) {
        addSource(
            GeoJsonSource(
                sourceId,
                URI("asset://kahramanmaras_mahalleler.geojson")
            )
        )
    }

    if (getLayer(layerId) == null) {
        val lineLayer = LineLayer(layerId, sourceId).withProperties(
            lineColor("#FF5722"),
            lineWidth(2.0f),
            lineOpacity(0.85f)
        )
        addLayer(lineLayer)
    }
}
