# -A-team-
## 로컬 설정

접속 정보·API 키는 저장소에 커밋하지 않습니다. 처음 clone(또는 pull) 후 아래 두 파일을 만들어 주세요.

```
cd pinmate/src/main/resources
copy db.properties.example db.properties     # Windows (macOS/Linux: cp)
copy api.properties.example api.properties
```

- `db.properties` : 본인 Oracle 계정(학번) 입력 — 없으면 서버가 시작되지 않습니다.
- `api.properties` : DART / 토스증권 API 키 입력
