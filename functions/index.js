const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

/**
 * Resolves showOnlineId for a newly created episode lacking one by matching its
 * relativePath against existing show_* summary documents on the same server.
 */
async function inheritShowOnlineId(serverId, fileRef, data) {
  if (data.type !== "episode") return;
  if (typeof data.showOnlineId === "number" && data.showOnlineId > 0) return;
  const relPath = typeof data.relativePath === "string" ? data.relativePath : "";
  if (!relPath || relPath.includes("/season_") || relPath.includes("#season")) return;

  try {
    const db = getFirestore();
    const showsSnap = await db
      .collection("servers")
      .doc(serverId)
      .collection("files")
      .where("type", "==", "show")
      .get();

    let bestLen = -1;
    let bestShowId = null;
    for (const doc of showsSnap.docs) {
      const sData = doc.data();
      const sPath = typeof sData.relativePath === "string" ? sData.relativePath.replace(/\/+$/, "") : "";
      const sId = Number(sData.showOnlineId);
      if (!sPath || !Number.isFinite(sId) || sId <= 0) continue;
      if (relPath.startsWith(sPath + "/") && sPath.length > bestLen) {
        bestLen = sPath.length;
        bestShowId = sId;
      }
    }

    if (bestShowId !== null) {
      await fileRef.update({ showOnlineId: bestShowId });
      console.log(`Inherited showOnlineId=${bestShowId} for ${fileRef.id} (${relPath})`);
    }
  } catch (err) {
    console.warn(`inheritShowOnlineId failed for ${fileRef.id}:`, err);
  }
}

/**
 * Triggers on newly created media files in /servers/{serverId}/files/{fileId}
 * across ANY server and sends a silent FCM data push to /topics/server_{serverId}.
 */
exports.onServerFileCreated = onDocumentCreated(
  {
    document: "servers/{serverId}/files/{fileId}",
    region: "asia-south2",
    maxInstances: 5,
  },
  async (event) => {
    const serverId = event.params.serverId;
    const fileId = event.params.fileId;
    const data = event.data ? event.data.data() : null;

    if (!serverId || !data) return;

    // Skip show summary stubs; movies and episodes carry the actual new media
    if (data.type === "show") return;

    if (event.data && event.data.ref) {
      await inheritShowOnlineId(serverId, event.data.ref, data);
    }

    const topic = `server_${serverId}`;
    try {
      await getMessaging().send({
        topic,
        data: {
          type: "sync_catalog",
          serverId: String(serverId),
          fileId: String(fileId),
        },
        android: {
          priority: "normal",
        },
      });
      console.log(`Sent silent FCM sync_catalog push to ${topic} for ${fileId}`);
    } catch (err) {
      console.error(`Failed sending FCM push to ${topic}:`, err);
    }
  }
);
