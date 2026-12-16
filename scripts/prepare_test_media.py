import sqlite3

conn = sqlite3.connect('test_media.db')
c = conn.cursor()

c.execute("UPDATE files SET date_added = date_modified WHERE media_type = 3 AND date_modified > 0")
print("Rows updated in test_media.db:", c.rowcount)
conn.commit()

# Verify top 15 ordered by date_modified DESC
query = """
SELECT _id, _data, COALESCE(m_name, s_name, name) as title, 
       date_added, date_modified,
       datetime(date_added, 'unixepoch'), datetime(date_modified, 'unixepoch')
FROM video
WHERE Archos_hiddenByUser = 0
GROUP BY CASE WHEN s_online_id IS NOT NULL AND s_online_id > 0 THEN s_online_id ELSE _id END
ORDER BY MAX(CASE WHEN date_modified > 0 THEN date_modified ELSE date_added END) DESC
LIMIT 15
"""
c.execute(query)
rows = c.fetchall()
print("Top 15 Recently Added in test_media.db:")
for i, r in enumerate(rows):
    print(f"{i+1}. {r[2]} ({r[6]})")
