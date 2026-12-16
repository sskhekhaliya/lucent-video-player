import sqlite3

def check(db_name):
    print(f"=== {db_name} ===")
    conn = sqlite3.connect(db_name)
    c = conn.cursor()
    c.execute("""
        SELECT _id, _data, date_added, date_modified, datetime(date_modified, 'unixepoch')
        FROM files 
        WHERE _data LIKE '%Game of Thrones%'
        ORDER BY date_modified DESC LIMIT 3
    """)
    for r in c.fetchall():
        print("GoT:", r)

    c.execute("""
        SELECT _id, _data, date_added, date_modified, datetime(date_modified, 'unixepoch')
        FROM files 
        WHERE _data LIKE '%Iron Man 3%'
        LIMIT 1
    """)
    for r in c.fetchall():
        print("IM3:", r)

check("test_media.db")
check("device_media.db")
