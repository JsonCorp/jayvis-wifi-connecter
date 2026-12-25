# jayvis-wifi-connecter

개요와 구조는 README.md를 본다.

## 작업 검토 파일 (필수)

이 저장소의 작업은 사용자가 작업 검토 대시보드(`jayvis-my-works-dashboard`)에서 검토한다. **작업을 끝내는 커밋에 검토 파일을 하나 넣고 push한다.** 대시보드가 GitHub에서 읽어 가므로 따로 등록하지 않는다.

- 위치: `reviews/YYYY-MM-DD-HHMM-영문-슬러그.json` (한국 시간). 사용자 요청 하나에 파일 하나이고, 이어서 한 작업은 같은 파일을 고친다
- 필수: `id`(확장자를 뺀 파일 이름), `title`(결과 중심), `summary`(무엇이 달라졌는지 2~4문장, 완료·일부 완료·보류), `importance`
- 해당할 때: `request`, `importance_reason`, `category`(기능·개선·버그·조사·시험·문서·인프라), `areas`[], `check_points`[{`text`, `where`}](사용자가 직접 해 볼 확인 1~4개), `decisions`[{`question`, `options`[]}](사용자가 정할 것만), `verification`[](실제로 실행한 것만), `not_verified`[](하지 못한 것을 숨기지 않는다), `commits`[](앞서 나눠 올린 커밋 SHA), `history`[], `follows`(수정 요청을 처리했으면 원래 항목의 `id`)
- `importance`: `critical` 보안·인증·키, 데이터 삭제, DB 구조 변경, 되돌리기 어려운 변경 / `high` 운영 배포, 사용자 결정 필요, 프로토콜·API·핵심 동작 변경, 검증하지 못한 기능 / `normal` 일반 기능·개선·버그 / `low` 문서·시험·정리
- 비밀번호, 토큰, 키, IP 주소, 개인정보, 통화 내용은 쓰지 않는다
