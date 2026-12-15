**What changes for the user**

**Decisions taken**, and what was left out.

- [ ] `mvn verify` passes; in `ui/`: `npm run lint`, `ng test`, `ng build`, and `npm run e2e:docker` when the UI changed
- [ ] No real data: no texts of vacancies, no real companies, no names, addresses or phone numbers
- [ ] A changed REST DTO: `scripts/openapi.sh` was run and both files are in the commit
- [ ] A changed stored document starts on a database of the earlier version (a default, or a `SchemaStep` with its test)
- [ ] `CHANGELOG.md` has a line under Unreleased, when a user would notice the change
- [ ] A new dependency, data file or font: its licence is named here and allows it
- [ ] A changed look: the screenshots were taken again and looked at (`npm run e2e:docker -- --update-snapshots=changed`, `scripts/readme-images.sh`)
